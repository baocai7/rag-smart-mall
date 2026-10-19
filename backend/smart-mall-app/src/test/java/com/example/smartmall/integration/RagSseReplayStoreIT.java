package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.rag.application.RagSseProperties;
import com.example.smartmall.rag.domain.RagSseEvent;
import com.example.smartmall.rag.domain.RagSseEventType;
import com.example.smartmall.rag.infrastructure.RedisRagSseReplayStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class RagSseReplayStoreIT {

    private static final String TRACE = "01K80000000000000000000031";
    private static final String KEY = "smart-mall:rag:sse:v1:" + TRACE;

    @Container
    private static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2-alpine")
            .withExposedPorts(6379);

    private static LettuceConnectionFactory connections;
    private static StringRedisTemplate redis;

    @BeforeAll
    static void connect() {
        connections = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
        connections.afterPropertiesSet();
        redis = new StringRedisTemplate(connections);
        redis.afterPropertiesSet();
    }

    @AfterAll
    static void close() {
        if (connections != null) connections.destroy();
    }

    @Test
    void concurrentAppendsRemainBoundedDeduplicatedAndExpiring() throws Exception {
        int maxEvents = 20;
        var store = new RedisRagSseReplayStore(redis, new ObjectMapper(),
                new RagSseProperties(Duration.ofSeconds(30), maxEvents, null));
        var gate = new CountDownLatch(1);
        List<java.util.concurrent.Future<?>> writes = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (int index = 0; index < 40; index++) {
                int sequence = index;
                writes.add(pool.submit(() -> {
                    gate.await();
                    store.append(event(sequence));
                    if (sequence == 39) store.append(event(sequence));
                    return null;
                }));
            }
            gate.countDown();
            for (var write : writes) write.get(5, TimeUnit.SECONDS);
        }

        List<RagSseEvent> retained = store.replayAfter(TRACE, null);
        assertThat(retained).hasSize(maxEvents);
        assertThat(retained).extracting(RagSseEvent::eventId).doesNotHaveDuplicates();
        assertThat(retained).allSatisfy(event -> assertThat(event.traceId()).isEqualTo(TRACE));
        assertThat(redis.opsForList().size(KEY)).isEqualTo(maxEvents);
        assertThat(redis.getExpire(KEY, TimeUnit.MILLISECONDS)).isBetween(1L, 30_000L);
    }

    private static RagSseEvent event(long sequence) {
        return new RagSseEvent(String.format("01K8%022d", sequence + 100), RagSseEventType.TOKEN,
                sequence, TRACE, java.util.Map.of("sequence", sequence, "text", "token-" + sequence));
    }
}
