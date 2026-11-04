package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.example.smartmall.file.domain.ObjectUrlSigner;
import com.example.smartmall.file.infrastructure.JdbcFileObjectRepository;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=2", "spring.datasource.hikari.connection-timeout=500",
        "smart-mall.search.product-worker.enabled=false", "smart-mall.search.product-rebuild.enabled=false",
        "smart-mall.search.product-cleanup.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.rag.recovery.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.infrastructure.minio.bucket=synthetic-product-media",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=",
        "smart-mall.embedding.base-url=http://127.0.0.1:1", "smart-mall.embedding.api-key=synthetic-placeholder",
        "smart-mall.embedding.model-name=synthetic-embedding", "smart-mall.embedding.dimensions=2",
        "spring.elasticsearch.uris=http://127.0.0.1:1",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class ProductMediaContentAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticProductMediaContent123!";
    static final String PATH = "/admin/files/997711004/content";
    static final String LIST = "/admin/categories";
    static final String SIGNED = "http://127.0.0.1:9000/synthetic-product-media/cover.png?X-Amz-Signature=test";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("product_media_content_authority_it").withUsername("test").withPassword("synthetic-test")
            .withCommand("--log-bin-trust-function-creators=1");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine")
            .withImagePullPolicy(n -> false).withExposedPorts(6379);
    @DynamicPropertySource static void props(DynamicPropertyRegistry r) {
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
    @Autowired PasswordEncoder encoder;
    @Autowired javax.sql.DataSource dataSource;
    @MockitoSpyBean JdbcFileObjectRepository repository;
    @MockitoBean ObjectUrlSigner urlSigner;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    final List<Map<String, Object>> requests = new ArrayList<>();
    final Map<String, Object> facts = new LinkedHashMap<>();
    boolean completed;

    @Test void currentPermissionAfterProductMediaContentWithholdsTheUrl() throws Exception {
        seed();
        when(urlSigner.signGet(anyString(), anyString(), any(Duration.class))).thenReturn(URI.create(SIGNED));
        String admin = login("media_content_auth_admin"), customer = login("media_content_auth_customer");
        get("admin-list", admin, LIST, 200);
        get("anonymous-content", null, PATH, 401);
        get("wrong-role-content", customer, PATH, 403);
        revoke();
        try { get("warm-jwt-content-revoked", admin, PATH, 403); }
        finally { restore(); }
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            get("warm-auth-db-unavailable", admin, PATH, 503);
        }
        get("sql-restored-list", admin, LIST, 200);
        var once = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (once.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).findManagedProductMedia(anyLong());
        try { get("permission-revoked-after-product-media-content", admin, PATH, 403); }
        finally { restore(); reset(repository); }
        var restored = get("grant-restored-content", admin, PATH, 307);
        assertThat(restored.headers().firstValue("Location").orElse("")).isEqualTo(SIGNED);
        get("invalid-content-id", admin, "/admin/files/not-an-id/content", 400);
        facts.putAll(Map.of("seededRows", 6, "modelBudgetAttempts", 0, "chatBudgetAttempts", 0,
                "embeddingBudgetAttempts", 0, "readAfterRevocation", true,
                "fileId", "997711004"));
        facts.put("location", SIGNED);
        completed = true;
    }

    void seed() {
        String hash = encoder.encode(PASSWORD);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (997711,'media_content_auth_admin',?,'Synthetic product media content','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (997712,'media_content_auth_customer',?,'Synthetic product media content','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 997711,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 997712,id FROM sys_role WHERE role_code='CUSTOMER'");
        jdbc.update("""
                INSERT INTO mall_category
                  (id, category_code, name, level, path, status)
                VALUES (997711001, 'CAT_MEDIA_CONTENT', 'Synthetic media content', 1, '/', 'ENABLED')
                """);
        jdbc.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES (997711002, 'PRODUCT-MEDIA-CONTENT', 997711001, 'Synthetic media content', 'DRAFT', 997711, 997711)
                """);
        jdbc.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES (997711004, 'synthetic-product-media', 'products/cover.png', 'cover.png',
                        'image/png', 128, UNHEX(SHA2('media-content-auth', 256)),
                        'PRODUCT_MEDIA', 'ACTIVE', 997711)
                """);
        jdbc.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order, alt_text)
                VALUES (997711005, 997711002, 997711004, 'IMAGE', 1, 0, 'Synthetic cover')
                """);
    }
    void revoke() {
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='catalog:manage'");
    }
    void restore() {
        jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='catalog:manage' WHERE r.role_code='PLATFORM_ADMIN'");
    }
    String login(String account) throws Exception {
        var request = HttpRequest.newBuilder(uri("/auth/login")).timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account", account, "password", PASSWORD))))
                .build();
        var result = http.send(request, HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case", "login-" + account, "status", result.statusCode()));
        assertThat(result.statusCode()).isEqualTo(200);
        return JSON.readTree(result.body()).path("data").path("accessToken").asText();
    }
    HttpResponse<String> get(String name, String token, String path, int expected) throws Exception {
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).GET();
        if (token != null) builder.header("Authorization", "Bearer " + token);
        var result = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case", name, "status", result.statusCode()));
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        if (expected == 200 || expected == 307) {
            assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        }
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        return result;
    }
    URI uri(String path) { return URI.create("http://127.0.0.1:" + port + "/api/v1" + path); }
    @AfterEach void save() throws Exception {
        var output = Path.of("target/gates/product-media-content-authority-http.json");
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "Actual JWT/MySQL/Redis product media content; SQL findManagedProductMedia then independent committed catalog:manage revocation withholds the signed URL."));
    }
}
