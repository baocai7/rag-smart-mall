package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.reset;

import com.example.smartmall.search.application.KnowledgeVersionIndexVerificationAdapter;
import com.example.smartmall.test.JwtTestKeys;
import com.example.smartmall.test.KnowledgeActionPayloads;
import com.fasterxml.jackson.databind.JsonNode;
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
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=",
        "smart-mall.embedding.base-url=http://127.0.0.1:1", "smart-mall.embedding.api-key=synthetic-placeholder",
        "smart-mall.embedding.model-name=synthetic-embedding", "smart-mall.embedding.dimensions=2",
        "spring.elasticsearch.uris=http://127.0.0.1:1",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class KnowledgePublicationActivateFinalAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticKnowledgePublishFence123!";
    static final String PATH = "/admin/knowledge/versions/998441200/publish";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("knowledge_publish_final_authority_it").withUsername("test").withPassword("synthetic-test")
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
    @MockitoSpyBean JdbcTemplate jdbc;
    @MockitoSpyBean KnowledgeVersionIndexVerificationAdapter verification;
    @Autowired PasswordEncoder encoder;
    @Autowired javax.sql.DataSource dataSource;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String, Object>> requests = new ArrayList<>();
    final Map<String, Object> facts = new LinkedHashMap<>();
    boolean completed;
    String body() throws Exception {
        return JSON.writeValueAsString(KnowledgeActionPayloads.body(998441200L, "publish", 0));
    }
    String invalidBody() throws Exception {
        return JSON.writeValueAsString(KnowledgeActionPayloads.body(998441200L, "publish", Integer.MAX_VALUE));
    }

    @Test void currentPermissionAfterKnowledgePublishWriteRollsBack() throws Exception {
        seedActors();
        String admin = login("knowledge_publish_auth_admin");
        String customer = login("knowledge_publish_auth_customer");
        call("admin-list", "GET", "/admin/knowledge/sources", admin, null, 200);
        seedVersion();
        doReturn(true).when(verification).verify(anyString(), anyString(), anyInt(), anyList());
        call("anonymous-publish", "POST", PATH, null, body(), 401);
        call("wrong-role-publish", "POST", PATH, customer, body(), 403);
        revoke();
        try { call("warm-jwt-publish-revoked", "POST", PATH, admin, body(), 403); }
        finally { restore(); }
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            call("warm-auth-db-unavailable", "POST", PATH, admin, body(), 503);
        }
        call("sql-restored-list", "GET", "/admin/knowledge/sources", admin, null, 200);
        var once = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (once.compareAndSet(false, true)) {
                try {
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                } catch (Exception exception) {
                    throw new IllegalStateException(exception);
                }
            }
            return result;
        }).when(jdbc).update(contains("SET status = 'ACTIVE'"), any(), any(), any(), any(), any());
        try { call("permission-revoked-after-knowledge-publish", "POST", PATH, admin, body(), 403); }
        finally { restore(); reset(jdbc); }
        assertThat(versionStatus()).isEqualTo("INDEXING");
        JsonNode published = JSON.readTree(call("grant-restored-publish", "POST", PATH, admin, body(), 200).body()).path("data");
        call("invalid-publish-body", "POST", PATH, admin, invalidBody(), 400);
        facts.put("seededRows", 2);
        facts.put("modelBudgetAttempts", 0);
        facts.put("chatBudgetAttempts", 0);
        facts.put("embeddingBudgetAttempts", 0);
        facts.put("writeAfterRevocation", true);
        facts.put("sourceId", "998441100");
        facts.put("versionId", published.path("versionId").asText());
        facts.put("status", published.path("status").asText());
        completed = true;
    }

    String versionStatus() {
        return jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=998441200", String.class);
    }
    void seedActors() {
        String hash = encoder.encode(PASSWORD);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998441,'knowledge_publish_auth_admin',?,'Synthetic knowledge publish fence','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998441,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998442,'knowledge_publish_auth_customer',?,'Synthetic knowledge publish fence','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998442,id FROM sys_role WHERE role_code='CUSTOMER'");
    }
    void seedVersion() {
        jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,source_type,title,status,created_by) VALUES (998441100,'PUBLISH-FENCE-441','FAQ','Publish fence source','ENABLED',998441)");
        jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status,chunk_count) VALUES (998441200,998441100,1,'Synthetic publish fence',UNHEX(SHA2('publish-fence',256)),'INDEXING',1)");
        jdbc.update("INSERT INTO ai_knowledge_chunk(id,source_id,knowledge_version_id,chunk_no,es_doc_id,page_from,page_to,token_count,content_hash,status) VALUES (998441300,998441100,998441200,1,'998441200:1',1,1,4,UNHEX(SHA2('publish-fence',256)),'INDEXED')");
        jdbc.update("INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,knowledge_version_id,stage,status,target_version,finished_at) VALUES (998441400,'KB-PUBLISH-FENCE-441',UNHEX(LPAD(HEX(998441400),64,'0')),'KNOWLEDGE_INDEX',998441200,'DONE','SUCCEEDED',1,UTC_TIMESTAMP(3))");
    }
    void revoke() {
        jdbc.update("DELETE FROM sys_user_role WHERE user_id=998441");
    }
    void restore() {
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 998441,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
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
    HttpResponse<String> call(String name, String method, String path, String token, String body, int expected) throws Exception {
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).method(method,
                body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (body != null) builder.header("Content-Type", "application/json").header("Origin", "http://localhost:5173");
        var result = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case", name, "status", result.statusCode()));
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        if (expected == 200) {
            assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        }
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        return result;
    }
    URI uri(String path) { return URI.create("http://127.0.0.1:" + port + "/api/v1" + path); }
    @AfterEach void save() throws Exception {
        var output = Path.of("target/gates/knowledge-publication-activate-final-authority-http.json");
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "JWT/MySQL/Redis knowledge publish write final authority; SQL ACTIVE update then independent committed PLATFORM_ADMIN role revocation rolls back the version. Index verification is stubbed. No model."));
    }
}
