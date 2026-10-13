package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.auth.application.ClientAddressFingerprintService;
import com.example.smartmall.auth.infrastructure.HmacSha256ValueHasher;
import com.example.smartmall.catalog.application.PublicProductCardQueryService;
import com.example.smartmall.search.api.PublicProductSearchController;
import com.example.smartmall.search.application.HybridProductSearchService;
import com.example.smartmall.search.application.PublicProductSearchService;
import com.example.smartmall.search.domain.ProductSearchIndexContract;
import com.example.smartmall.search.domain.ProductSearchPage;
import com.example.smartmall.search.application.PublicProductSearchTelemetryRecorder;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import com.example.smartmall.search.infrastructure.PublicProductSearchProperties;
import com.example.smartmall.search.infrastructure.RedisPublicSearchRateLimiter;
import com.example.smartmall.shared.error.RateLimitException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class PublicSearchRateLimiterIT {
    @Container
    private static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2-alpine")
            .withExposedPorts(6379);
    private static LettuceConnectionFactory connections;
    private static StringRedisTemplate redis;
    private static final ClientAddressFingerprintService FINGERPRINTS = new ClientAddressFingerprintService(
            new HmacSha256ValueHasher(Base64.getEncoder().encodeToString(
                    "public-search-it-only-hmac-key-32".getBytes(StandardCharsets.UTF_8))));

    @BeforeAll
    static void connect() {
        connections = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
        connections.afterPropertiesSet();
        redis = new StringRedisTemplate(connections);
        redis.afterPropertiesSet();
    }

    @AfterAll
    static void close() { if (connections != null) { connections.destroy(); } }

    @Test
    void concurrentRequestsAdmitExactlyTheLimitWithExpiringHmacKey() throws Exception {
        var limiter = limiter(5);
        var gate = new CountDownLatch(1);
        List<Future<Boolean>> attempts = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(12)) {
            for (int i = 0; i < 24; i++) {
                attempts.add(pool.submit(() -> {
                    gate.await();
                    try { limiter.checkAllowed("203.0.113.10"); return true; }
                    catch (RateLimitException exception) { return false; }
                }));
            }
            gate.countDown();
            int admitted = 0;
            for (var attempt : attempts) { if (attempt.get(5, TimeUnit.SECONDS)) { admitted++; } }
            assertThat(admitted).isEqualTo(5);
        }
        var key = key("203.0.113.10");
        assertThat(key).doesNotContain("203.0.113.10");
        assertThat(redis.opsForValue().get(key)).isEqualTo("5");
        assertThat(redis.getExpire(key, TimeUnit.MILLISECONDS)).isBetween(1L, 30_000L);
    }

    @Test
    void expiredWindowAndMissingExpiryDoNotCreatePermanentBan() throws Exception {
        var limiter = limiter(1);
        String address = "203.0.113.11";
        limiter.checkAllowed(address);
        assertThatThrownBy(() -> limiter.checkAllowed(address)).isInstanceOf(RateLimitException.class);
        redis.expire(key(address), Duration.ofMillis(1));
        Thread.sleep(20);
        limiter.checkAllowed(address);
        redis.persist(key(address));
        limiter.checkAllowed(address); // Repair an existing key without expiry.
        assertThat(redis.getExpire(key(address), TimeUnit.MILLISECONDS)).isBetween(1L, 30_000L);
    }

    @Test
    void changingForwardedHeadersCannotBypassHttpLimitButDifferentRemoteAddressCan() throws Exception {
        var retrieval = mock(HybridProductSearchService.class);
        var contracts = mock(ProductSearchIndexProvisioner.class);
        var cards = mock(PublicProductCardQueryService.class);
        when(contracts.configuredContract()).thenReturn(new ProductSearchIndexContract("rate-it", 1, 2));
        when(retrieval.searchKeywords(any(), any())).thenReturn(new ProductSearchPage(List.of(), 0, true, 1, 20));
        var service = new PublicProductSearchService(retrieval, contracts, cards,
                new PublicProductSearchProperties(false), limiter(2), mock(PublicProductSearchTelemetryRecorder.class));
        var mvc = MockMvcBuilders.standaloneSetup(new PublicProductSearchController(service)).build();
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(get("/api/v1/search/products").param("q", "耳机")
                            .with(request -> { request.setRemoteAddr("203.0.113.12"); return request; })
                            .header("X-Forwarded-For", "198.51.100." + attempt))
                    .andExpect(status().isOk());
        }
        var rejected = mvc.perform(get("/api/v1/search/products").param("q", "耳机")
                        .with(request -> { request.setRemoteAddr("203.0.113.12"); return request; })
                        .header("X-Forwarded-For", "198.51.100.99"))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("ERR-008"))
                .andExpect(header().string("Cache-Control", "no-store")).andReturn();
        assertThat(Long.parseLong(rejected.getResponse().getHeader("Retry-After"))).isBetween(1L, 30L);
        mvc.perform(get("/api/v1/search/products").param("q", "耳机")
                        .with(request -> { request.setRemoteAddr("203.0.113.13"); return request; }))
                .andExpect(status().isOk());
    }

    private RedisPublicSearchRateLimiter limiter(int maximum) {
        return new RedisPublicSearchRateLimiter(redis,
                new PublicProductSearchProperties(false, maximum, Duration.ofSeconds(30)), FINGERPRINTS);
    }

    private String key(String address) {
        return "smart-mall:rate:public-search:" + FINGERPRINTS.forPublicSearch(address);
    }
}
