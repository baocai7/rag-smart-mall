package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.auth.domain.AccessTokenIssuer;
import com.example.smartmall.auth.domain.RbacCache;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.sql.Connection;
import java.time.Duration;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Real signed JWT, database RBAC, Redis and HTTP; no injected test authentication or business mocks. */
@Testcontainers
@Timeout(30)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN",
        "spring.datasource.hikari.maximum-pool-size=3", "spring.datasource.hikari.minimum-idle=1",
        "smart-mall.rag.recovery.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.search.product-worker.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class RoleAccessGateIT {
    private static final List<String> ROLES = List.of("CUSTOMER", "CUSTOMER_SERVICE", "PRODUCT_OPERATOR", "FULFILLMENT_OPERATOR", "PLATFORM_ADMIN");
    private static final long BASE = 917_000L;
    private static final ObjectMapper JSON = new ObjectMapper();
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("role_gate_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", MYSQL::getJdbcUrl);
        r.add("spring.datasource.username", MYSQL::getUsername);
        r.add("spring.datasource.password", MYSQL::getPassword);
        r.add("spring.data.redis.host", REDIS::getHost);
        r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        r.add("spring.data.redis.password", () -> "");
        r.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        r.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired HikariDataSource pool;
    @Autowired AccessTokenIssuer issuer;
    @Autowired RbacCache cache;
    final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final Map<String, String> tokens = new LinkedHashMap<>();
    static final List<Map<String, Object>> observations = new ArrayList<>();

    @BeforeEach
    void fixtures() {
        for (String role : ROLES) {
            long id = userId(role);
            String name = "role_gate_" + role.toLowerCase(Locale.ROOT);
            jdbc.update("INSERT IGNORE INTO sys_user (id, username, password_hash, nickname, status) VALUES (?, ?, 'unused', 'Synthetic role', 'ACTIVE')", id, name);
            jdbc.update("INSERT IGNORE INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = ?", id, role);
            cache.invalidate(id);
            // Deliberately advertise roles other than the database assignment.
            tokens.put(role, issuer.issue(id, name, role.equals("PLATFORM_ADMIN")
                    ? List.of("CUSTOMER") : List.of("PLATFORM_ADMIN", "CUSTOMER", "FULFILLMENT_OPERATOR")).value());
        }
        jdbc.update("INSERT IGNORE INTO sys_user (id, username, password_hash, nickname, status) VALUES (?, 'role_gate_other', 'unused', 'Other synthetic', 'ACTIVE')", BASE + 10);
        jdbc.update("INSERT IGNORE INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = 'CUSTOMER'", BASE + 10);
    }

    @ParameterizedTest
    @CsvSource({
        "CUSTOMER,/api/v1/cart,/api/v1/admin/platform/model-budget",
        "CUSTOMER_SERVICE,/api/v1/admin/cs/faqs,/api/v1/admin/warehouses",
        "PRODUCT_OPERATOR,/api/v1/admin/products,/api/v1/admin/platform/model-budget",
        "FULFILLMENT_OPERATOR,/api/v1/admin/warehouses,/api/v1/admin/cs/faqs",
        "PLATFORM_ADMIN,/api/v1/admin/platform/model-budget,/api/v1/cart"
    })
    void databaseRolesControlNormalAndForbiddenHttpDespiteConflictingTokenClaims(String role, String allowed, String forbidden) throws Exception {
        assertResponse(role + ":normal", request("GET", allowed, tokens.get(role), null), 200, "0");
        assertResponse(role + ":vertical", request("GET", forbidden, tokens.get(role), null), 403, "ERR-003");
    }

    @ParameterizedTest
    @CsvSource({"CUSTOMER,/api/v1/cart", "CUSTOMER_SERVICE,/api/v1/admin/cs/faqs",
        "PRODUCT_OPERATOR,/api/v1/admin/products", "FULFILLMENT_OPERATOR,/api/v1/admin/warehouses",
        "PLATFORM_ADMIN,/api/v1/admin/platform/model-budget"})
    void coldAuthorizationFailsClosedForEachRoleWhenDatabasePoolIsUnavailable(String role, String path) throws Exception {
        cache.invalidate(userId(role));
        List<Connection> held = new ArrayList<>();
        try {
            for (int i = 0; i < pool.getMaximumPoolSize(); i++) held.add(pool.getConnection());
            var unavailable = request("GET", path, tokens.get(role), null);
            assertResponse(role + ":dependency", unavailable, 503, "ERR-009");
            assertThat(unavailable.headers().firstValue("Retry-After")).contains("1");
            assertThat(unavailable.headers().firstValue("Cache-Control")).contains("no-store");
            assertThat(unavailable.body()).doesNotContain("jdbc:mysql", "HikariPool", "synthetic-test");
        } finally {
            for (Connection connection : held) connection.close();
        }
        assertResponse(role + ":recovery", request("GET", path, tokens.get(role), null), 200, "0");
    }

    @Test
    void guestCanBrowseButCannotEnterCartOrAdmin() throws Exception {
        assertResponse("guest:normal", request("GET", "/api/v1/products", null, null), 200, "0");
        assertResponse("guest:customer-denied", request("GET", "/api/v1/cart", null, null), 401, "ERR-004");
        assertResponse("guest:admin-denied", request("GET", "/api/v1/admin/cs/faqs", null, null), 401, "ERR-004");
    }

    @Test
    void customerCannotReadOrDeleteOtherCustomersAddress() throws Exception {
        String other = issuer.issue(BASE + 10, "role_gate_other", List.of("CUSTOMER")).value();
        String body = JSON.writeValueAsString(Map.of("receiver", "Synthetic receiver", "phone", "13800138000",
                "provinceCode", "110000", "cityCode", "110100", "districtCode", "110105", "detail", "Synthetic road 1", "isDefault", true));
        var created = request("POST", "/api/v1/users/me/addresses", other, body);
        assertResponse("owner:created", created, 201, "0");
        String id = JSON.readTree(created.body()).path("data").path("id").asText();
        String own = tokens.get("CUSTOMER");
        var list = request("GET", "/api/v1/users/me/addresses", own, null);
        assertResponse("owner:filtered", list, 200, "0");
        assertThat(JSON.readTree(list.body()).path("data")).isEmpty();
        assertResponse("owner:foreign-delete", request("DELETE", "/api/v1/users/me/addresses/" + id, own, null), 404, "ERR-005");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_address WHERE id = ? AND deleted_at IS NULL", Integer.class, Long.parseLong(id))).isEqualTo(1);
    }

    @Test
    void disabledAccountCannotUseStillValidSignedTokenAfterCacheInvalidation() throws Exception {
        long id = userId("CUSTOMER_SERVICE");
        try {
            assertResponse("disabled:warm", request("GET", "/api/v1/admin/cs/faqs", tokens.get("CUSTOMER_SERVICE"), null), 200, "0");
            jdbc.update("UPDATE sys_user SET status = 'DISABLED' WHERE id = ?", id);
            cache.invalidate(id);
            assertResponse("disabled:denied", request("GET", "/api/v1/admin/cs/faqs", tokens.get("CUSTOMER_SERVICE"), null), 401, "ERR-004");
        } finally {
            jdbc.update("UPDATE sys_user SET status = 'ACTIVE' WHERE id = ?", id);
            cache.invalidate(id);
        }
    }

    private long userId(String role) { return BASE + ROLES.indexOf(role) + 1; }
    private HttpResponse<String> request(String method, String path, String token, String body) throws Exception {
        var b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(10));
        if (token != null) b.header("Authorization", "Bearer " + token);
        if (body != null) b.header("Content-Type", "application/json");
        return client.send(b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }
    private void assertResponse(String name, HttpResponse<String> r, int status, String code) throws Exception {
        observations.add(Map.of("case", name, "status", r.statusCode()));
        assertThat(r.statusCode()).as(name).isEqualTo(status);
        assertThat(JSON.readTree(r.body()).path("code").asText()).as(name + " code").isEqualTo(code);
    }
    @AfterAll
    static void writeObservations() throws Exception {
        Path output = Path.of(System.getProperty("smartmall.gate.role-output", "target/gates/role-http.json"));
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of("scope", "Real HTTP/JWT/MySQL/Redis; synthetic users only; no business mocks", "observations", observations));
    }
}
