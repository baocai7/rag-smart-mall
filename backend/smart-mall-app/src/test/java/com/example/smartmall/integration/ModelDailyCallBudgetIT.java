package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.example.smartmall.bootstrap.model.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.model.ModelCallBudget.Kind;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.*;

/** UTC windows and atomic admission against disposable Redis; no shared keys or model traffic. */
@Testcontainers
class ModelDailyCallBudgetIT {
    static final String CHAT = "smart-mall:model:{daily-budget}:CHAT";
    static final String EMBEDDING = "smart-mall:model:{daily-budget}:EMBEDDING";
    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2-alpine").withExposedPorts(6379);
    static LettuceConnectionFactory connections;
    static StringRedisTemplate redis;

    @BeforeAll
    static void connect() {
        connections = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
        connections.afterPropertiesSet();
        redis = new StringRedisTemplate(connections);
        redis.afterPropertiesSet();
    }

    @BeforeEach
    void previousDay() {
        // Overwrite only these synthetic container fixtures. No DEL/flush/cleanup SQL.
        for (String key : List.of(CHAT, EMBEDDING)) {
            redis.opsForHash().putAll(key, Map.of("day", "0", "used", "1000000"));
        }
    }

    @AfterAll
    static void close() { if (connections != null) connections.destroy(); }

    @Test
    void concurrentAppInstancesShareOneHardLimit() throws Exception {
        var first = budget(7, 3);
        var second = budget(7, 3);
        var start = new CountDownLatch(1);
        List<Future<Boolean>> attempts = new ArrayList<>();
        var pool = Executors.newFixedThreadPool(16);
        try {
            for (int i = 0; i < 32; i++) {
                var instance = i % 2 == 0 ? first : second;
                attempts.add(pool.submit(() -> {
                    if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Test start timed out.");
                    try { instance.consume(Kind.CHAT); return true; }
                    catch (RateLimitException exception) {
                        assertThat(exception.retryAfterSeconds()).isBetween(1L, 86400L);
                        return false;
                    }
                }));
            }
            start.countDown();
            int allowed = 0;
            for (var attempt : attempts) if (attempt.get(5, TimeUnit.SECONDS)) allowed++;
            assertThat(allowed).isEqualTo(7);
            assertThat(redis.opsForHash().get(CHAT, "used")).isEqualTo("7");
        } finally { start.countDown(); pool.shutdownNow(); }
    }

    @Test
    void chatAndEmbeddingCapsAreIndependentAndHaveBoundedExpiry() {
        var budget = budget(1, 2);
        budget.consume(Kind.CHAT);
        assertThatThrownBy(() -> budget.consume(Kind.CHAT)).isInstanceOf(RateLimitException.class);
        budget.consume(Kind.EMBEDDING);
        budget.consume(Kind.EMBEDDING);
        assertThatThrownBy(() -> budget.consume(Kind.EMBEDDING)).isInstanceOf(RateLimitException.class);
        assertThat(redis.opsForHash().get(CHAT, "used")).isEqualTo("1");
        assertThat(redis.opsForHash().get(EMBEDDING, "used")).isEqualTo("2");
        assertThat(redis.getExpire(CHAT)).isBetween(86399L, 172800L);
    }

    @Test
    void previousUtcDayResetsAndRestartDoesNotRestoreCapacity() {
        budget(1, 1).consume(Kind.CHAT);
        assertThat(redis.opsForHash().get(CHAT, "used")).isEqualTo("1");
        assertThatThrownBy(() -> budget(1, 1).consume(Kind.CHAT)).isInstanceOf(RateLimitException.class);
        redis.opsForHash().putAll(CHAT, Map.of("day", "0", "used", "1000000"));
        budget(1, 1).consume(Kind.CHAT);
        assertThat(redis.opsForHash().get(CHAT, "used")).isEqualTo("1");
    }

    @Test
    void zeroDisablesCallsAndCorruptCounterFailsClosed() {
        assertThatThrownBy(() -> budget(0, 0).consume(Kind.CHAT)).isInstanceOf(RateLimitException.class);
        var budget = budget(2, 2);
        budget.consume(Kind.EMBEDDING);
        redis.opsForHash().put(EMBEDDING, "used", "-1");
        assertUnavailable(() -> budget.consume(Kind.EMBEDDING));
        redis.opsForHash().put(EMBEDDING, "used", "invalid");
        assertUnavailable(() -> budget.consume(Kind.EMBEDDING));
        redis.opsForHash().put(EMBEDDING, "day", "999999999");
        assertUnavailable(() -> budget.consume(Kind.EMBEDDING));
    }

    @Test
    void redisOutageOrUnknownDecisionNeverAllowsProviderCall() {
        var broken = mock(StringRedisTemplate.class);
        when(broken.execute(org.mockito.ArgumentMatchers.<RedisScript<Long>>any(),
                org.mockito.ArgumentMatchers.<List<String>>any(), org.mockito.ArgumentMatchers.<Object[]>any()))
                .thenThrow(new DataAccessResourceFailureException("synthetic private redis details"));
        var budget = new RedisModelCallBudget(broken, new ModelCallBudgetProperties());
        assertUnavailable(() -> budget.consume(Kind.CHAT));
        reset(broken);
        assertUnavailable(() -> budget.consume(Kind.CHAT));
    }

    @Test
    void invalidLimitsAreRejectedRatherThanDisablingTheGate() {
        assertThatThrownBy(() -> new ModelCallBudgetProperties(-1, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ModelCallBudgetProperties(1, 1_000_001)).isInstanceOf(IllegalArgumentException.class);
    }

    private RedisModelCallBudget budget(int chat, int embeddings) {
        return new RedisModelCallBudget(redis, new ModelCallBudgetProperties(chat, embeddings));
    }

    private void assertUnavailable(org.assertj.core.api.ThrowableAssert.ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                .hasMessage("Model call budget control is temporarily unavailable.")
                .extracting(error -> ((ApiException) error).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
}
