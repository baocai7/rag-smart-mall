package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.rag.application.RagConcurrencyProperties;
import com.example.smartmall.rag.application.RagStreamExecutionProperties;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.RagConcurrencyAdmission;
import com.example.smartmall.rag.infrastructure.RedisRagConcurrencyAdmission;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.error.RateLimitException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.springframework.dao.DataAccessResourceFailureException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.mockito.ArgumentMatchers;

@Testcontainers
class RagConcurrencyAdmissionIT {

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
        if (connections != null) {
            connections.destroy();
        }
    }

    @Test
    void ownerAndModelLimitsAreAtomicAndPermitReleaseIsIdempotent() throws Exception {
        var admission = admission(1, 2);
        ConversationOwner owner = new ConversationOwner(7L, null);
        var gate = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var rejected = new CountDownLatch(7);
        List<Future<Boolean>> attempts = new ArrayList<>();
        List<RagConcurrencyAdmission.Permit> permits = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 8; i++) {
                attempts.add(pool.submit(() -> {
                    gate.await();
                    try {
                        var permit = admission.acquire(owner);
                        synchronized (permits) {
                            permits.add(permit);
                        }
                        release.await();
                        return true;
                    } catch (RateLimitException exception) {
                        rejected.countDown();
                        return false;
                    }
                }));
            }
            gate.countDown();
            boolean allRejected = rejected.await(5, TimeUnit.SECONDS);
            release.countDown();
            assertThat(allRejected).isTrue();
            int admitted = 0;
            for (var attempt : attempts) {
                if (attempt.get(5, TimeUnit.SECONDS)) {
                    admitted++;
                }
            }
            assertThat(admitted).isEqualTo(1);
        } finally {
            permits.forEach(RagConcurrencyAdmission.Permit::close);
        }
        var permit = admission.acquire(owner);
        try {
            permit.close();
            permit.close();
            assertThat(permit).isNotNull();
        } finally {
            permit.close();
        }
    }

    @Test
    void modelLimitIsSharedByDifferentOwnersAndExplicitReleaseRestoresCapacity() {
        var admission = admission(2, 1);
        var first = admission.acquire(new ConversationOwner(11L, null));
        assertThatThrownBy(() -> admission.acquire(new ConversationOwner(12L, null)))
                .isInstanceOf(RateLimitException.class)
                .satisfies(error -> assertThat(((RateLimitException) error).retryAfterSeconds()).isPositive());
        first.close();
        try (var second = admission.acquire(new ConversationOwner(12L, null))) {
            assertThat(second).isNotNull();
        }
    }

    @Test
    void interruptedGenerationThreadReleasesPermitAndPreservesInterruptFlag() {
        var admission = admission(1, 1);
        var owner = new ConversationOwner(44L, null);
        var permit = admission.acquire(owner);
        try {
            Thread.currentThread().interrupt();
            permit.close();
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
        try (var replacement = admission.acquire(owner)) {
            assertThat(replacement).isNotNull();
        }
    }

    @Test
    void guestAndUserQuotasAreIndependentAndOwnerValuesAreNotRedisKeys() {
        var admission = new RedisRagConcurrencyAdmission(redis,
                new RagConcurrencyProperties(2, 1, 4),
                new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1));
        ConversationOwner guest = new ConversationOwner(null, new byte[32]);
        var guestPermit = admission.acquire(guest);
        try {
            assertThatThrownBy(() -> admission.acquire(guest))
                    .isInstanceOf(RateLimitException.class);
            try (var otherGuest = admission.acquire(new ConversationOwner(null, new byte[] {
                    1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0
            }));
                    var firstUser = admission.acquire(new ConversationOwner(23L, null));
                    var secondUser = admission.acquire(new ConversationOwner(23L, null))) {
                var ownerKeys = redis.keys("smart-mall:rag:{admission}:owner:*");
                assertThat(ownerKeys).isNotNull().allSatisfy(key ->
                        assertThat(key).matches("smart-mall:rag:\\{admission}:owner:[0-9a-f]{64}"));
                assertThat(otherGuest).isNotNull();
                assertThat(firstUser).isNotNull();
                assertThat(secondUser).isNotNull();
            }
        } finally {
            guestPermit.close();
        }
    }

    @Test
    void expiredOwnerAndModelLeasesArePrunedBeforeAdmission() {
        var admission = admission(1, 1);
        ConversationOwner owner = new ConversationOwner(31L, null);
        var stale = admission.acquire(owner);
        var keys = redis.keys("smart-mall:rag:{admission}:*");
        assertThat(keys).hasSize(2);
        for (String key : keys) {
            String token = redis.opsForZSet().range(key, 0, 0).iterator().next();
            redis.opsForZSet().add(key, token, 1);
        }

        try (var replacement = admission.acquire(owner)) {
            assertThat(replacement).isNotNull();
        } finally {
            stale.close();
        }
    }

    @Test
    void redisFailureFailsClosedAsDependencyUnavailable() {
        var broken = mock(StringRedisTemplate.class);
        when(broken.execute(ArgumentMatchers.<RedisScript<String>>any(),
                ArgumentMatchers.<List<String>>any(), ArgumentMatchers.<Object[]>any()))
                .thenThrow(new DataAccessResourceFailureException("redis down"));
        var admission = new RedisRagConcurrencyAdmission(broken,
                new RagConcurrencyProperties(1, 1, 1),
                new RagStreamExecutionProperties(Duration.ofMillis(100), 1, 1));
        assertThatThrownBy(() -> admission.acquire(new ConversationOwner(1L, null)))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    private RedisRagConcurrencyAdmission admission(int ownerLimit, int modelLimit) {
        return new RedisRagConcurrencyAdmission(redis,
                new RagConcurrencyProperties(ownerLimit, ownerLimit, modelLimit),
                new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1));
    }
}
