package com.example.smartmall.performance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

import com.example.smartmall.auth.application.ClientAddressFingerprintService;
import com.example.smartmall.auth.application.ReplaceUserRolesCommand;
import com.example.smartmall.auth.application.UserRoleAdministrationService;
import com.example.smartmall.auth.domain.AccessTokenIssuer;
import com.example.smartmall.auth.domain.RbacCache;
import com.example.smartmall.catalog.domain.DictionaryCache;
import com.example.smartmall.search.application.HybridProductSearchService;
import com.example.smartmall.search.domain.ProductSearchIndexContract;
import com.example.smartmall.search.domain.ProductSearchPage;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Actual loopback application HTTP/SQL/Redis; search retrieval alone is synthetic. */
@Testcontainers
@Timeout(20)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN",
        "spring.datasource.hikari.maximum-pool-size=3", "spring.datasource.hikari.minimum-idle=1",
        "smart-mall.rag.recovery.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.search.product-worker.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.search.public-api.rate-max-requests=5", "smart-mall.search.public-api.rate-window=30s",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class HttpResourceBoundariesIT {
    private static final long ADMIN = 916_001L;
    private static final long ACTOR = 916_002L;
    private static final String DICTIONARY_KEY = "smart-mall:catalog:dictionary:v1:PRODUCT_STATUS";
    private static final String DICTIONARY_PATH = "/api/v1/dictionaries/PRODUCT_STATUS/items";
    private static final String BUDGET_PATH = "/api/v1/admin/platform/model-budget";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final List<Map<String, Object>> OBSERVATIONS = new ArrayList<>();

    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("http_resource_boundaries_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine")
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> "");
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired HikariDataSource pool;
    @Autowired StringRedisTemplate redis;
    @Autowired RbacCache rbacCache;
    @Autowired DictionaryCache dictionaries;
    @Autowired AccessTokenIssuer tokens;
    @Autowired UserRoleAdministrationService roles;
    @Autowired ClientAddressFingerprintService fingerprints;
    @MockitoBean HybridProductSearchService retrieval;
    @MockitoBean ProductSearchIndexProvisioner contracts;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private String adminToken;

    @BeforeEach
    void fixture() {
        jdbc.update("INSERT IGNORE INTO sys_user (id, username, password_hash, nickname, status) VALUES (?, 'resource_admin', 'synthetic', 'Fixture', 'ACTIVE')", ADMIN);
        jdbc.update("INSERT IGNORE INTO sys_user (id, username, password_hash, nickname, status) VALUES (?, 'resource_actor', 'synthetic', 'Fixture', 'ACTIVE')", ACTOR);
        jdbc.update("DELETE FROM sys_user_role WHERE user_id IN (?, ?)", ADMIN, ACTOR);
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = 'PLATFORM_ADMIN'", ADMIN);
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = 'PLATFORM_ADMIN'", ACTOR);
        rbacCache.invalidate(ADMIN);
        dictionaries.invalidate("PRODUCT_STATUS");
        redis.delete("smart-mall:rate:public-search:" + fingerprints.forPublicSearch("127.0.0.1"));
        adminToken = tokens.issue(ADMIN, "resource_admin", List.of("PLATFORM_ADMIN")).value();
        when(contracts.configuredContract()).thenReturn(new ProductSearchIndexContract("resource-http-it", 1, 2));
        when(retrieval.searchKeywords(any(), any())).thenReturn(new ProductSearchPage(List.of(), 0, true, 1, 20));
    }

    @Test
    void dictionaryCacheHitSucceedsWhenEveryDatabaseConnectionIsBorrowed() throws Exception {
        assertThat(get(DICTIONARY_PATH, null).statusCode()).isEqualTo(200);
        assertThat(redis.getExpire(DICTIONARY_KEY, TimeUnit.MILLISECONDS)).isPositive();
        var held = borrowEntirePool();
        try {
            var response = get(DICTIONARY_PATH, null);
            observe("dictionary_cache_hit_saturated_pool", response);
            assertThat(response.statusCode()).isEqualTo(200);
        } finally { release(held); }
    }

    @Test
    void modelBudgetSnapshotRequiresDatabaseEvenWhenRbacCacheIsWarm() throws Exception {
        assertThat(get(BUDGET_PATH, adminToken).statusCode()).isEqualTo(200);
        assertThat(rbacCache.find(ADMIN)).isPresent();
        var held = borrowEntirePool();
        try {
            var response = get(BUDGET_PATH, adminToken);
            observe("rbac_cache_hit_saturated_pool_model_budget_db_recheck", response);
            assertThat(response.statusCode()).isEqualTo(503);
            assertThat(response.headers().firstValue("Retry-After")).contains("1");
            assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        } finally { release(held); }
        assertThat(get(BUDGET_PATH, adminToken).statusCode()).isEqualTo(200);
    }

    @Test
    void uncachedAuthorizationUnderPoolSaturationReturns503RatherThanInvalidCredentials() throws Exception {
        assertThat(rbacCache.find(ADMIN)).isEmpty();
        var held = borrowEntirePool();
        try {
            var response = get(BUDGET_PATH, adminToken);
            observe("rbac_cache_miss_saturated_pool", response);
            assertThat(response.statusCode()).isEqualTo(503);
            assertThat(response.headers().firstValue("Retry-After")).contains("1");
            assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
            assertThat(JSON.readTree(response.body()).path("code").asText()).isEqualTo("ERR-009");
            assertThat(get(BUDGET_PATH, "invalid-synthetic-token").statusCode()).isEqualTo(401);
        } finally { release(held); }
        assertThat(get(BUDGET_PATH, adminToken).statusCode()).isEqualTo(200);
    }

    @Test
    void databaseBoundHttpRequestFailsWithRetryable503AndRecoversAfterPoolRelease() throws Exception {
        var held = borrowEntirePool();
        try {
            var response = get("/api/v1/products", null);
            observe("catalog_saturated_pool", response);
            assertThat(response.statusCode()).isEqualTo(503);
            assertThat(response.headers().firstValue("Retry-After")).contains("1");
            assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
            var error = JSON.readTree(response.body());
            assertThat(error.path("code").asText()).isEqualTo("ERR-009");
            assertThat(error.path("message").asText()).doesNotContain("synthetic-test", "jdbc:", "Hikari");
        } finally { release(held); }
        assertThat(get("/api/v1/products", null).statusCode()).isEqualTo(200);
    }

    @Test
    void expiredAndCorruptDictionaryCacheEntriesReloadFromMysqlWithFiniteTtl() throws Exception {
        assertThat(get(DICTIONARY_PATH, null).statusCode()).isEqualTo(200);
        String before = redis.opsForValue().get(DICTIONARY_KEY);
        jdbc.update("UPDATE sys_dict_type SET type_name = 'Synthetic updated dictionary' WHERE type_code = 'PRODUCT_STATUS'");
        assertThat(get(DICTIONARY_PATH, null).body()).doesNotContain("Synthetic updated dictionary");
        redis.expire(DICTIONARY_KEY, Duration.ofMillis(1));
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (Boolean.TRUE.equals(redis.hasKey(DICTIONARY_KEY)) && System.nanoTime() < deadline) Thread.sleep(10);
        assertThat(redis.hasKey(DICTIONARY_KEY)).isFalse();
        assertThat(get(DICTIONARY_PATH, null).body()).contains("Synthetic updated dictionary");
        assertThat(redis.opsForValue().get(DICTIONARY_KEY)).isNotEqualTo(before);
        redis.opsForValue().set(DICTIONARY_KEY, "invalid-synthetic-json");
        assertThat(get(DICTIONARY_PATH, null).statusCode()).isEqualTo(200);
        assertThat(redis.getExpire(DICTIONARY_KEY, TimeUnit.MILLISECONDS)).isBetween(1L, 600_000L);
        assertThat(JSON.readTree(redis.opsForValue().get(DICTIONARY_KEY)).path("typeCode").asText()).isEqualTo("PRODUCT_STATUS");
    }

    @Test
    void committedRoleRevocationInvalidatesCachedAuthoritiesForTheSameSignedJwt() throws Exception {
        assertThat(get(BUDGET_PATH, adminToken).statusCode()).isEqualTo(200);
        assertThat(rbacCache.find(ADMIN)).isPresent();
        var jwt = org.springframework.security.oauth2.jwt.Jwt.withTokenValue("synthetic-actor")
                .header("alg", "none")
                .subject(Long.toUnsignedString(ACTOR))
                .claim("roles", List.of("PLATFORM_ADMIN"))
                .build();
        var authentication = new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(
                jwt, List.of(
                        new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"),
                        new org.springframework.security.core.authority.SimpleGrantedAuthority("rbac:manage")));
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(authentication);
        try {
            roles.replaceRoles(new ReplaceUserRolesCommand(ADMIN, Set.of("CUSTOMER"), ACTOR, Set.of("PLATFORM_ADMIN")));
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
        assertThat(rbacCache.find(ADMIN)).isEmpty();
        assertThat(get(BUDGET_PATH, adminToken).statusCode()).isEqualTo(403);
        assertThat(rbacCache.find(ADMIN).orElseThrow().roles()).containsExactly("CUSTOMER");
    }

    @Test
    void concurrentRealHttpSearchAdmitsExactlyFiveAndIgnoresSpoofedForwardedAddresses() throws Exception {
        List<Integer> statuses = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(8)) {
            var start = new java.util.concurrent.CountDownLatch(1);
            List<java.util.concurrent.Future<HttpResponse<String>>> pending = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                int attempt = i;
                pending.add(executor.submit(() -> {
                    start.await();
                    return client.send(HttpRequest.newBuilder(uri("/api/v1/search/products?q=synthetic&mode=bm25"))
                            .timeout(Duration.ofSeconds(8)).header("X-Forwarded-For", "203.0.113." + attempt)
                            .GET().build(), HttpResponse.BodyHandlers.ofString());
                }));
            }
            start.countDown();
            for (var request : pending) {
                var response = request.get(10, TimeUnit.SECONDS);
                statuses.add(response.statusCode());
                if (response.statusCode() == 429) {
                    assertThat(Long.parseLong(response.headers().firstValue("Retry-After").orElseThrow())).isBetween(1L, 30L);
                    assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
                }
            }
        }
        assertThat(statuses.stream().filter(status -> status == 200).count()).isEqualTo(5);
        assertThat(statuses.stream().filter(status -> status == 429).count()).isEqualTo(15);
        verify(retrieval, times(5)).searchKeywords(any(), any());
        OBSERVATIONS.add(Map.of("case", "concurrent_search_rate_limit", "requests", 20, "admitted", 5, "limited", 15));
    }

    private List<Connection> borrowEntirePool() throws Exception {
        List<Connection> held = new ArrayList<>();
        try {
            for (int i = 0; i < pool.getMaximumPoolSize(); i++) held.add(pool.getConnection());
            assertThat(pool.getHikariPoolMXBean().getActiveConnections()).isEqualTo(pool.getMaximumPoolSize());
            return held;
        } catch (Exception | AssertionError failure) { release(held); throw failure; }
    }

    private void release(List<Connection> held) throws Exception {
        for (Connection connection : held) connection.close();
        assertThat(pool.getHikariPoolMXBean().getActiveConnections()).isZero();
    }

    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + path); }
    private HttpResponse<String> get(String path, String token) throws Exception {
        var request = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(8));
        if (token != null) request.header("Authorization", "Bearer " + token);
        long start = System.nanoTime();
        var response = client.send(request.GET().build(), HttpResponse.BodyHandlers.ofString());
        lastElapsedMs = (System.nanoTime() - start) / 1_000_000d;
        return response;
    }
    private double lastElapsedMs;
    private void observe(String name, HttpResponse<String> response) {
        OBSERVATIONS.add(Map.of("case", name, "status", response.statusCode(), "elapsedMs", lastElapsedMs));
    }

    @AfterAll
    static void writeEvidence() throws Exception {
        Path output = Path.of("target/performance/http-resource-boundaries.json");
        Files.createDirectories(output.getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "scope", "Actual loopback application HTTP, MySQL and Redis; only search retrieval is mocked.",
                "poolMaximum", 3, "connectionTimeoutMs", 3000, "observations", OBSERVATIONS));
    }
}
