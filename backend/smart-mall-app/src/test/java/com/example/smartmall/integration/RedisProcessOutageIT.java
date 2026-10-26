package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.auth.domain.AuthorizationSnapshot;
import com.example.smartmall.auth.domain.LoginPolicy;
import com.example.smartmall.auth.infrastructure.RbacProperties;
import com.example.smartmall.auth.infrastructure.RedisLoginRateLimiter;
import com.example.smartmall.auth.infrastructure.RedisRbacCache;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.trade.domain.CheckoutPreviewSnapshot;
import com.example.smartmall.trade.infrastructure.RedisCheckoutPreviewStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

class RedisProcessOutageIT {

    @Test
    void authAndCheckoutPoliciesRemainExplicitWhenRedisProcessStops() {
        try (GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7.2.14-alpine"))
                .withExposedPorts(6379)
                .waitingFor(Wait.forListeningPort())) {
            redis.start();
            var primary = template(redis);
            var hasher = (com.example.smartmall.auth.domain.SensitiveValueHasher)
                    value -> value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            var limiter = new RedisLoginRateLimiter(primary, hasher,
                    new LoginPolicy(5, Duration.ofMinutes(10), Duration.ofMinutes(15),
                            10, 5, Duration.ofMinutes(1)));
            var cache = new RedisRbacCache(primary, new ObjectMapper(), new RbacProperties(Duration.ofMinutes(5)));
            var objectMapper = new ObjectMapper().findAndRegisterModules();
            var checkout = new RedisCheckoutPreviewStore(primary, objectMapper);
            var authorization = new AuthorizationSnapshot(42, "synthetic", Set.of("CUSTOMER"), Set.of("order:read"));
            var preview = new CheckoutPreviewSnapshot(42, 7, Instant.EPOCH, List.of(),
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, Instant.EPOCH, Instant.EPOCH.plusSeconds(300));

            cache.put(authorization);
            assertThat(cache.find(42)).contains(authorization);
            checkout.save("synthetic-token", preview, Duration.ofMinutes(5));
            assertThat(checkout.find("synthetic-token")).contains(preview);
            limiter.checkAllowed("127.0.0.1", "synthetic-user");

            redis.stop();
            assertThat(cache.find(42)).isEmpty(); // RBAC cache is a performance cache; repository remains authoritative.
            assertThatThrownBy(() -> limiter.checkAllowed("127.0.0.1", "synthetic-user"))
                    .isInstanceOf(ApiException.class)
                    .satisfies(error -> assertThat(((ApiException) error).errorCode())
                            .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
            assertThatThrownBy(() -> checkout.find("synthetic-token"))
                    .isInstanceOf(ApiException.class)
                    .satisfies(error -> assertThat(((ApiException) error).errorCode())
                            .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
            assertThatThrownBy(() -> checkout.save("synthetic-token", preview, Duration.ofMinutes(5)))
                    .isInstanceOf(ApiException.class)
                    .satisfies(error -> assertThat(((ApiException) error).errorCode())
                            .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));

            redis.start();
            var recovered = template(redis);
            assertThat(recovered.hasKey("synthetic-token")).isFalse();
            var recoveredCheckout = new RedisCheckoutPreviewStore(recovered, objectMapper);
            recoveredCheckout.save("synthetic-token", preview, Duration.ofMinutes(5));
            assertThat(recoveredCheckout.find("synthetic-token")).contains(preview);
            ((LettuceConnectionFactory) recovered.getConnectionFactory()).destroy();
            ((LettuceConnectionFactory) primary.getConnectionFactory()).destroy();
        }
    }

    private StringRedisTemplate template(GenericContainer<?> redis) {
        var factory = new LettuceConnectionFactory(redis.getHost(), redis.getMappedPort(6379));
        factory.afterPropertiesSet();
        var template = new StringRedisTemplate(factory);
        template.afterPropertiesSet();
        return template;
    }
}
