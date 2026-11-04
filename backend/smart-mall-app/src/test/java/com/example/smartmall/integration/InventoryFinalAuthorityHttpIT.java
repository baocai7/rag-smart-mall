package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;

import com.example.smartmall.auth.domain.RbacCache;
import com.example.smartmall.fulfillment.domain.InventoryAdjustment;
import com.example.smartmall.fulfillment.infrastructure.JdbcInventoryAdjustmentRepository;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Prepared integration gate: execution requires separately approved isolated MySQL/Redis
 * startup, synthetic fixture writes and Testcontainers container cleanup. No image pulls.
 * The spy only observes/delegates real JDBC writes and coordinates a committed revocation;
 * it never supplies a business result or a replacement database response.
 */
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN",
        "spring.datasource.hikari.maximum-pool-size=4", "spring.datasource.hikari.minimum-idle=2",
        "spring.datasource.hikari.connection-timeout=500",
        "smart-mall.search.product-cleanup.enabled=false", "smart-mall.search.product-rebuild.enabled=false",
        "smart-mall.search.product-worker.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.rag.recovery.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.admin.audit-export.enabled=false", "smart-mall.infrastructure.minio.enabled=false",
        "smart-mall.infrastructure.minio.access-key=synthetic", "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=",
        "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=",
        "spring.elasticsearch.uris=http://127.0.0.1:1", "management.health.elasticsearch.enabled=false",
        "spring.data.redis.repositories.enabled=false", "spring.data.redis.ssl.enabled=false",
        "smart-mall.security.rbac.cache-ttl=10m",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk="
})
class InventoryFinalAuthorityHttpIT {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PASSWORD = "SyntheticInventoryActorFence123!";
    private static final long ADMIN = 999901, OPERATOR = 999902, CUSTOMER = 999903;
    private static final long CUSTOM_OPERATOR = 999904, CUSTOM_ROLE_ID = 999910;
    private static final String CUSTOM_ROLE = "SYNTHETIC_INVENTORY_OPERATOR";
    private static final long CATEGORY = 999911, PRODUCT = 999912, SKU = 999913;
    private static final long WAREHOUSE_ONE = 999920, WAREHOUSE_TWO = 999921;
    private static final long INVENTORY_ONE = 999930, INVENTORY_TWO = 999931;
    private static final String ORIGINAL_KEY = "999901-original-adjustment";
    private static final String MOVED_KEY = "999901-moved-adjustment";
    private static final String ROLLBACK_KEY = "999901-revoked-after-ledger";
    private static final String REVOKED_PERMISSION = "synthetic:inventory:actor-fa-unused";

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withDatabaseName("inventory_actor_final_authority_it")
            .withUsername("test").withPassword("synthetic-test");
    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine")
            .withImagePullPolicy(name -> false).withExposedPorts(6379);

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
    @Autowired PasswordEncoder encoder;
    @Autowired RbacCache rbac;
    @Autowired HikariDataSource pool;
    @MockitoSpyBean JdbcInventoryAdjustmentRepository adjustments;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final List<Map<String, Object>> observations = Collections.synchronizedList(new ArrayList<>());
    private final Map<String, Object> facts = Collections.synchronizedMap(new LinkedHashMap<>());
    private boolean completed;

    @Test
    @Timeout(120)
    void currentDatabaseAuthorityAndWarehouseScopeGovernWarmJwtReadsWritesAndReplays() throws Exception {
        fixtures();
        String admin = login(ADMIN), operator = login(OPERATOR), customer = login(CUSTOMER);
        get("anonymous-inventory", null, inventory(), 401);
        get("customer-inventory", customer, inventory(), 403);
        assertInventoryIds(get("administrator-all-warehouses", admin, inventory(), 200),
                Set.of(INVENTORY_ONE, INVENTORY_TWO));
        assertInventoryIds(get("operator-current-warehouse", operator, inventory(), 200), Set.of(INVENTORY_ONE));
        warm(OPERATOR, "FULFILLMENT_OPERATOR");
        warm(ADMIN, "PLATFORM_ADMIN");

        var first = adjust("first-adjustment", operator, INVENTORY_ONE, ORIGINAL_KEY, 1, 4, 200);
        assertThat(first.headers().firstValue("Idempotent-Replayed")).contains("false");
        assertThat(data(first).path("afterOnHand").asInt()).isEqualTo(21);
        var replay = adjust("same-key-same-request-replay", operator, INVENTORY_ONE, ORIGINAL_KEY, 1, 4, 200);
        assertThat(replay.headers().firstValue("Idempotent-Replayed")).contains("true");
        assertState(INVENTORY_ONE, 21, 5, 5);
        assertThat(logs(ORIGINAL_KEY)).isEqualTo(1);

        jdbc.update("UPDATE sys_user_warehouse SET warehouse_id=? WHERE user_id=? AND warehouse_id=?",
                WAREHOUSE_TWO, OPERATOR, WAREHOUSE_ONE);
        warm(OPERATOR, "FULFILLMENT_OPERATOR");
        assertInventoryIds(get("same-jwt-after-current-warehouse-reassignment", operator, inventory(), 200),
                Set.of(INVENTORY_TWO));
        get("former-warehouse-ledger-not-readable", operator, ledger(INVENTORY_ONE), 404);
        adjust("former-warehouse-idempotent-replay-denied", operator, INVENTORY_ONE, ORIGINAL_KEY, 1, 4, 404);
        assertState(INVENTORY_ONE, 21, 5, 5);
        assertThat(logs(ORIGINAL_KEY)).isEqualTo(1);
        adjust("new-warehouse-adjustment", operator, INVENTORY_TWO, MOVED_KEY, 1, 2, 200);
        assertState(INVENTORY_TWO, 11, 2, 3);

        jdbc.update("UPDATE sys_user SET status='DISABLED' WHERE id=?", OPERATOR);
        try {
            warm(OPERATOR, "FULFILLMENT_OPERATOR");
            rejectedReadAndWrite("disabled-current-user", operator);
        } finally {
            jdbc.update("UPDATE sys_user SET status='ACTIVE' WHERE id=?", OPERATOR);
        }
        jdbc.update("UPDATE sys_user SET deleted_at=CURRENT_TIMESTAMP(3) WHERE id=?", OPERATOR);
        try {
            warm(OPERATOR, "FULFILLMENT_OPERATOR");
            rejectedReadAndWrite("deleted-current-user", operator);
        } finally {
            jdbc.update("UPDATE sys_user SET deleted_at=NULL WHERE id=?", OPERATOR);
        }

        jdbc.update("UPDATE sys_role SET status='DISABLED' WHERE role_code='FULFILLMENT_OPERATOR'");
        try {
            warm(OPERATOR, "FULFILLMENT_OPERATOR");
            rejectedReadAndWrite("disabled-current-role", operator);
        } finally {
            jdbc.update("UPDATE sys_role SET status='ACTIVE' WHERE role_code='FULFILLMENT_OPERATOR'");
        }
        replaceRole(OPERATOR, "FULFILLMENT_OPERATOR", "CUSTOMER");
        try {
            warm(OPERATOR, "FULFILLMENT_OPERATOR");
            rejectedReadAndWrite("removed-current-working-role", operator);
        } finally {
            replaceRole(OPERATOR, "CUSTOMER", "FULFILLMENT_OPERATOR");
        }

        revokeInventoryPermission();
        try {
            warm(OPERATOR, "FULFILLMENT_OPERATOR");
            rejectedReadAndWrite("actor-role-revoked-current-inventory-permission", operator);
        } finally {
            restoreInventoryPermission();
        }
        assertInventoryIds(get("same-jwt-after-permission-restoration", operator, inventory(), 200),
                Set.of(INVENTORY_TWO));

        replaceRole(ADMIN, "PLATFORM_ADMIN", "FULFILLMENT_OPERATOR");
        try {
            warm(ADMIN, "PLATFORM_ADMIN");
            assertInventoryIds(get("cached-admin-current-db-downgraded-to-one-warehouse", admin, inventory(), 200),
                    Set.of(INVENTORY_ONE));
            get("cached-admin-cannot-read-other-warehouse-ledger", admin, ledger(INVENTORY_TWO), 404);
            adjust("cached-admin-cannot-adjust-other-warehouse", admin, INVENTORY_TWO,
                    "999901-downgraded-admin", 1, 3, 404);
            assertThat(logs("999901-downgraded-admin")).isZero();
        } finally {
            replaceRole(ADMIN, "FULFILLMENT_OPERATOR", "PLATFORM_ADMIN");
        }

        AtomicBoolean revokeOnce = new AtomicBoolean(true);
        doAnswer(invocation -> {
            InventoryAdjustment adjustment = invocation.getArgument(0);
            Object result = invocation.callRealMethod();
            if (ROLLBACK_KEY.equals(adjustment.idempotencyKey()) && revokeOnce.compareAndSet(true, false)) {
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                assertThat(logs(ROLLBACK_KEY)).isEqualTo(1);
                assertState(INVENTORY_TWO, 12, 2, 4);
                CompletableFuture.runAsync(this::revokePermissionOnIndependentConnection)
                        .get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(adjustments).insertAdjustment(any());
        try {
            warm(OPERATOR, "FULFILLMENT_OPERATOR");
            adjust("committed-revocation-after-real-inventory-and-ledger-write", operator,
                    INVENTORY_TWO, ROLLBACK_KEY, 1, 3, 403);
            assertThat(revokeOnce).isFalse();
            assertThat(facts).containsEntry("independentRevocationCommitted", true);
            assertState(INVENTORY_TWO, 11, 2, 3);
            assertThat(logs(ROLLBACK_KEY)).isZero();
        } finally {
            restoreInventoryPermission();
            doCallRealMethod().when(adjustments).insertAdjustment(any());
        }
        adjust("same-failed-key-succeeds-after-permission-restoration", operator,
                INVENTORY_TWO, ROLLBACK_KEY, 1, 3, 200);
        assertState(INVENTORY_TWO, 12, 2, 4);
        assertThat(logs(ROLLBACK_KEY)).isEqualTo(1);
        warm(OPERATOR, "FULFILLMENT_OPERATOR");
        try (var heldOne = pool.getConnection(); var heldTwo = pool.getConnection(); var heldThree = pool.getConnection(); var heldFour = pool.getConnection()) {
            assertThat(heldOne.isClosed()).isFalse();
            assertThat(heldTwo.isClosed()).isFalse();
            assertThat(heldThree.isClosed()).isFalse();
            assertThat(heldFour.isClosed()).isFalse();
            get("warm-jwt-current-authorization-db-unavailable", operator, inventory(), 503);
        }
        assertInventoryIds(get("current-authorization-db-recovery", operator, inventory(), 200),
                Set.of(INVENTORY_TWO));
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM mall_inventory_log
                WHERE warehouse_id IN (?,?) AND sku_id=? AND biz_type='ADJUST'
                """, Integer.class, WAREHOUSE_ONE, WAREHOUSE_TWO, SKU)).isEqualTo(3);

        // The public contract permits any active role with an explicit inventory grant.
        // Add this independent actor only after the original three-ledger assertions.
        customGrantFixtures();
        String custom = login(CUSTOM_OPERATOR);
        assertInventoryIds(get("custom-granted-role-own-warehouse-inventory", custom, inventory(), 200),
                Set.of(INVENTORY_ONE));
        warm(CUSTOM_OPERATOR, CUSTOM_ROLE);
        assertThat(rbac.find(CUSTOM_OPERATOR).orElseThrow().roles()).doesNotContain("PLATFORM_ADMIN");
        var warehouses = data(get("custom-granted-role-own-warehouse-list", custom,
                "/api/v1/admin/warehouses", 200)).path("items");
        assertThat(warehouses.size()).isEqualTo(1);
        assertThat(warehouses.path(0).path("id").asText()).isEqualTo(Long.toString(WAREHOUSE_ONE));
        var originalLedger = data(get("custom-granted-role-reads-existing-warehouse-ledger", custom,
                ledger(INVENTORY_ONE), 200));
        assertThat(originalLedger.path("total").asInt()).isEqualTo(1);
        assertThat(originalLedger.path("items").path(0).path("id").asText())
                .isEqualTo(data(first).path("ledgerId").asText());
        assertThat(originalLedger.path("items").path(0).path("actorUserId").asText())
                .isEqualTo(Long.toString(OPERATOR));
        get("custom-granted-role-other-warehouse-ledger-denied", custom, ledger(INVENTORY_TWO), 404);
        adjust("custom-granted-role-other-warehouse-adjustment-denied", custom, INVENTORY_TWO,
                "999901-custom-cross-warehouse", 1, 4, 404);
        assertThat(logs("999901-custom-cross-warehouse")).isZero();
        var customAdjustment = adjust("custom-granted-role-own-warehouse-adjustment", custom, INVENTORY_ONE,
                "999901-custom-own-warehouse", 1, 5, 200);
        assertThat(data(customAdjustment).path("actorUserId").asText()).isEqualTo(Long.toString(CUSTOM_OPERATOR));
        assertState(INVENTORY_ONE, 22, 5, 6);
        assertState(INVENTORY_TWO, 12, 2, 4);
        assertThat(logs("999901-custom-own-warehouse")).isEqualTo(1);
        assertThat(data(get("custom-granted-role-sees-new-own-ledger", custom, ledger(INVENTORY_ONE), 200))
                .path("total").asInt()).isEqualTo(2);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM mall_inventory_log
                WHERE warehouse_id IN (?,?) AND sku_id=? AND biz_type='ADJUST'
                """, Integer.class, WAREHOUSE_ONE, WAREHOUSE_TWO, SKU)).isEqualTo(4);
        for (String table : List.of("ai_chat_message", "ai_trace", "ops_index_job", "ops_outbox_event")) {
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class)).as(table).isZero();
        }
        facts.put("originalScenarioAdjustmentLedgers", 3);
        facts.put("finalAdjustmentLedgers", 4);
        facts.put("explicitCustomRoleGrant", Map.of("userId", CUSTOM_OPERATOR, "roleId", CUSTOM_ROLE_ID,
                "roleCode", CUSTOM_ROLE, "warehouseId", WAREHOUSE_ONE));
        facts.put("applicationHttpRequestsIncludingLogins", observations.size());
        facts.put("modelRequests", 0);
        facts.put("fixtureIds", List.of(ADMIN, OPERATOR, CUSTOMER, CUSTOM_OPERATOR, CUSTOM_ROLE_ID, CATEGORY, PRODUCT, SKU,
                WAREHOUSE_ONE, WAREHOUSE_TWO, INVENTORY_ONE, INVENTORY_TWO));
        completed = true;
    }

    private void rejectedReadAndWrite(String name, String token) throws Exception {
        get(name + "-read", token, inventory(), 403);
        String key = "999901-" + name;
        adjust(name + "-write", token, INVENTORY_TWO, key, 1, 3, 403);
        assertState(INVENTORY_TWO, 11, 2, 3);
        assertThat(logs(key)).isZero();
    }

    private void warm(long userId, String role) {
        var cached = rbac.find(userId).orElseThrow();
        assertThat(cached.roles()).contains(role);
        assertThat(cached.permissions()).contains("inventory:manage");
    }

    private void replaceRole(long userId, String before, String after) {
        int changed = jdbc.update("""
                UPDATE sys_user_role SET role_id=(SELECT id FROM sys_role WHERE role_code=?)
                WHERE user_id=? AND role_id=(SELECT id FROM sys_role WHERE role_code=?)
                """, after, userId, before);
        assertThat(changed).isEqualTo(1);
    }

    private void revokeInventoryPermission() {
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", OPERATOR)).isEqualTo(1);
    }

    private void restoreInventoryPermission() {
        assertThat(jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='FULFILLMENT_OPERATOR'", OPERATOR)).isEqualTo(1);
    }

    private void revokePermissionOnIndependentConnection() {
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
        try (var connection = pool.getConnection();
             var statement = connection.prepareStatement(
                     "DELETE FROM sys_user_role WHERE user_id=?")) {
            assertThat(connection.getAutoCommit()).isTrue();
            statement.setLong(1, OPERATOR);
            assertThat(statement.executeUpdate()).isEqualTo(1);
            facts.put("independentRevocationCommitted", true);
        } catch (java.sql.SQLException exception) {
            throw new IllegalStateException("Synthetic inventory actor role revocation failed.", exception);
        }
    }

    private void fixtures() {
        for (long userId : List.of(ADMIN, OPERATOR, CUSTOMER)) {
            jdbc.update("""
                    INSERT INTO sys_user(id,username,password_hash,nickname,status)
                    VALUES (?,?,?,'Synthetic inventory authority','ACTIVE')
                    """, userId, "inventory_authority_" + userId, encoder.encode(PASSWORD));
            String role = userId == ADMIN ? "PLATFORM_ADMIN" : userId == OPERATOR ? "FULFILLMENT_OPERATOR" : "CUSTOMER";
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",
                    userId, role);
        }
        jdbc.update("""
                INSERT INTO mall_category(id,parent_id,category_code,name,level,path,status)
                VALUES (?,NULL,'SYNTHETIC-INVENTORY-999901','Synthetic inventory root',1,'/','ENABLED')
                """, CATEGORY);
        jdbc.update("""
                INSERT INTO mall_product(id,product_no,category_id,title,status,created_by,updated_by)
                VALUES (?,'SYNTHETIC-INVENTORY-999901',?,'Synthetic inventory product','ON_SALE',?,?)
                """, PRODUCT, CATEGORY, ADMIN, ADMIN);
        jdbc.update("""
                INSERT INTO mall_sku(id,product_id,sku_code,spec_json,spec_hash,sale_price,status)
                VALUES (?,?,'SYNTHETIC-INVENTORY-999901',JSON_OBJECT(),
                        UNHEX(SHA2('synthetic-inventory-999901',256)),99.00,'ENABLED')
                """, SKU, PRODUCT);
        jdbc.update("""
                INSERT INTO mall_warehouse(id,warehouse_code,name,status) VALUES
                (?,'SYNTHETIC-INV-999901-A','Synthetic inventory warehouse A','ENABLED'),
                (?,'SYNTHETIC-INV-999901-B','Synthetic inventory warehouse B','ENABLED')
                """, WAREHOUSE_ONE, WAREHOUSE_TWO);
        jdbc.update("""
                INSERT INTO sys_user_warehouse(user_id,warehouse_id,assigned_by) VALUES (?,?,?),(?,?,?)
                """, OPERATOR, WAREHOUSE_ONE, ADMIN, ADMIN, WAREHOUSE_ONE, ADMIN);
        jdbc.update("""
                INSERT INTO mall_inventory(id,warehouse_id,sku_id,on_hand_qty,reserved_qty,version)
                VALUES (?,?,?,20,5,4),(?,?,?,10,2,2)
                """, INVENTORY_ONE, WAREHOUSE_ONE, SKU, INVENTORY_TWO, WAREHOUSE_TWO, SKU);
    }

    private void customGrantFixtures() {
        jdbc.update("""
                INSERT INTO sys_user(id,username,password_hash,nickname,status)
                VALUES (?,?,?,'Synthetic explicit inventory grant','ACTIVE')
                """, CUSTOM_OPERATOR, "inventory_authority_" + CUSTOM_OPERATOR, encoder.encode(PASSWORD));
        jdbc.update("""
                INSERT INTO sys_role(id,role_code,role_name,built_in,status)
                VALUES (?,?,'Synthetic explicit inventory operator',0,'ACTIVE')
                """, CUSTOM_ROLE_ID, CUSTOM_ROLE);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (?,?)", CUSTOM_OPERATOR, CUSTOM_ROLE_ID);
        assertThat(jdbc.update("""
                INSERT INTO sys_role_permission(role_id,permission_id)
                SELECT ?,id FROM sys_permission WHERE permission_code='inventory:manage'
                """, CUSTOM_ROLE_ID)).isEqualTo(1);
        jdbc.update("INSERT INTO sys_user_warehouse(user_id,warehouse_id,assigned_by) VALUES (?,?,?)",
                CUSTOM_OPERATOR, WAREHOUSE_ONE, ADMIN);
    }

    private void assertInventoryIds(HttpResponse<String> response, Set<Long> expected) throws Exception {
        JsonNode page = data(response);
        Set<Long> ids = new HashSet<>();
        for (JsonNode row : page.path("items")) {
            ids.add(Long.parseLong(row.path("id").asText()));
        }
        assertThat(ids).isEqualTo(expected);
        assertThat(page.path("total").asInt()).isEqualTo(expected.size());
    }

    private void assertState(long inventoryId, int onHand, int reserved, int version) {
        var state = jdbc.queryForMap("SELECT on_hand_qty,reserved_qty,version FROM mall_inventory WHERE id=?", inventoryId);
        assertThat(((Number) state.get("on_hand_qty")).intValue()).isEqualTo(onHand);
        assertThat(((Number) state.get("reserved_qty")).intValue()).isEqualTo(reserved);
        assertThat(((Number) state.get("version")).intValue()).isEqualTo(version);
    }

    private int logs(String key) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM mall_inventory_log WHERE idempotency_key=? AND biz_type='ADJUST'",
                Integer.class, key);
    }

    private String login(long userId) throws Exception {
        var response = request("login-" + userId, null, "POST", "/api/v1/auth/login",
                JSON.writeValueAsString(Map.of("account", "inventory_authority_" + userId, "password", PASSWORD)),
                null, 200);
        String token = data(response).path("accessToken").asText();
        assertThat(token).isNotBlank();
        return token;
    }

    private HttpResponse<String> get(String name, String token, String path, int status) throws Exception {
        return request(name, token, "GET", path, null, null, status);
    }

    private HttpResponse<String> adjust(String name, String token, long inventoryId, String key,
            int delta, int version, int status) throws Exception {
        return request(name, token, "POST", inventory() + "/" + inventoryId + "/adjustments",
                JSON.writeValueAsString(Map.of("deltaOnHand", delta, "version", version, "reason", "Synthetic count")),
                key, status);
    }

    private HttpResponse<String> request(String name, String token, String method, String path,
            String body, String key, int status) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(10));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (key != null) builder.header("Idempotency-Key", key);
        if (body != null) builder.header("Content-Type", "application/json");
        var response = http.send(builder.method(method, body == null
                ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
        observations.add(Map.of("case", name, "status", response.statusCode(),
                "traceId", response.headers().firstValue("X-Trace-Id").orElse("")));
        assertThat(response.statusCode()).as(name + " " + response.body()).isEqualTo(status);
        assertThat(response.body()).doesNotContain("SQLSTATE", "INSERT INTO", "UPDATE sys_", "jdbc:", "password_hash");
        if (status >= 400) {
            assertThat(JSON.readTree(response.body()).path("code").asText()).startsWith("ERR-");
        }
        return response;
    }

    private JsonNode data(HttpResponse<String> response) throws Exception {
        return JSON.readTree(response.body()).path("data");
    }

    private String inventory() { return "/api/v1/admin/inventory"; }
    private String ledger(long id) { return inventory() + "/" + id + "/logs"; }

    @AfterEach
    void archive() throws Exception {
        Path output = Path.of(System.getProperty("smartmall.gate.inventory-actor-final-authority-output",
                "target/gates/inventory-actor-final-authority-http.json"));
        Files.createDirectories(output.toAbsolutePath().getParent());
        String result = JSON.writerWithDefaultPrettyPrinter().writeValueAsString(Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed,
                "applicationHttpRequestsIncludingLogins", observations.size(), "requests", observations, "facts", facts,
                "scope", "Synthetic isolated MySQL/Redis, real HTTP login and warm JWT/cache, current inventory authority, live warehouse reassignment, actual JDBC write then independent committed revocation",
                "limitations", "Single application and synthetic fixtures; no formal provider, frontend, multi-instance, process death, or system acceptance"));
        Files.writeString(output, result, StandardOpenOption.CREATE_NEW);
    }
}
