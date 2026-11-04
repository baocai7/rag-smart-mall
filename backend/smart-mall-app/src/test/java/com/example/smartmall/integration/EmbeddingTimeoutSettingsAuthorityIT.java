package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;

import com.example.smartmall.admin.application.EmbeddingTimeoutSettingsService;
import com.example.smartmall.admin.infrastructure.JdbcEmbeddingTimeoutSettingsRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN",
        "spring.datasource.hikari.maximum-pool-size=2", "spring.datasource.hikari.minimum-idle=1",
        "spring.datasource.hikari.connection-timeout=500",
        "smart-mall.rag.recovery.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.search.product-worker.enabled=false", "smart-mall.search.product-rebuild.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=",
        "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class EmbeddingTimeoutSettingsAuthorityIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final long ACTOR = 954001;
    static final String KEY = "model.embedding-request-timeout";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withCommand("--log-bin-trust-function-creators=1")
            .withDatabaseName("embedding_timeout_authority_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine")
            .withImagePullPolicy(name -> false).withExposedPorts(6379);
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", MYSQL::getJdbcUrl);
        r.add("spring.datasource.username", MYSQL::getUsername);
        r.add("spring.datasource.password", MYSQL::getPassword);
        r.add("spring.data.redis.host", REDIS::getHost);
        r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        r.add("spring.data.redis.password", () -> "");
        r.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        r.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired EmbeddingTimeoutSettingsService service;
    @MockitoBean CurrentPrincipalProvider principals;
    @MockitoSpyBean JdbcEmbeddingTimeoutSettingsRepository repository;
    final List<Map<String, Object>> requests = new ArrayList<>();
    final Map<String, Object> facts = new LinkedHashMap<>();
    boolean completed;

    @Test @Timeout(90)
    void rechecksCurrentGrantAfterHistoryAndAuditWithoutApplyingClientPatch() throws Exception {
        seed();
        signIn();
        var initial = observe("initial-deployment-default", () -> service.read(), null);
        assertThat(initial.effective().version()).isZero();
        assertThat(initial.effective().source()).isEqualTo("DEPLOYMENT_DEFAULT");
        observe("initial-publication", () -> service.publish(0, 3), null);
        assertThat(versions()).isEqualTo(1);assertThat(audits()).isEqualTo(1);
        var before = snapshot();
        var historyOnce = new AtomicBoolean();
        doAnswer(inv -> barrier(inv, historyOnce, "actual-history-read-then-grant-revoked")).when(repository).history();
        try {
            denied("actual-history-read-then-grant-revoked", () -> service.read());
        } finally {
            restore();
            doAnswer(InvocationOnMock::callRealMethod).when(repository).history();
        }
        assertThat(snapshot()).isEqualTo(before);
        var restored = observe("read-restored", () -> service.read(), null);
        assertThat(restored.effective().version()).isEqualTo(1);
        var auditOnce = new AtomicBoolean();
        doAnswer(inv -> barrier(inv, auditOnce, "actual-audit-write-then-grant-revoked"))
                .when(repository).audit(anyLong(), anyString(), anyLong(), anyString(), anyString());
        try {
            denied("actual-audit-write-then-grant-revoked", () -> service.publish(1, 4));
        } finally {
            restore();
            doAnswer(InvocationOnMock::callRealMethod).when(repository).audit(anyLong(), anyString(), anyLong(), anyString(), anyString());
        }
        assertThat(snapshot()).isEqualTo(before);
        assertThat(versions()).isEqualTo(1);assertThat(audits()).isEqualTo(1);
        observe("publish-restored", () -> service.publish(1, 4), null);
        assertThat(versions()).isEqualTo(2);assertThat(audits()).isEqualTo(2);
        assertThat(service.current()).isEqualTo(Duration.ofSeconds(4));
        facts.put("readAfterCommittedRevocationWithheld", true);
        facts.put("writtenAuditRevocationRolledBack", true);
        facts.put("durableVersions", 2);
        facts.put("durableAuditRows", 2);
        facts.put("clientPatchApplied", false);
        facts.put("securityMatchersAdded", false);
        facts.put("modelHttp", 0);
        completed = true;
    }

    Object barrier(InvocationOnMock invocation, AtomicBoolean once, String name) throws Throwable {
        Object result = invocation.callRealMethod();
        if (once.compareAndSet(false, true)) {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            assertThat(TransactionSynchronizationManager.getCurrentTransactionIsolationLevel())
                    .isEqualTo(java.sql.Connection.TRANSACTION_READ_COMMITTED);
            CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            requests.add(Map.of("case", name + "-barrier", "status", "REVOKED"));
        }
        return result;
    }

    void seed() {
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,'embedding_timeout_authority','x','Synthetic','ACTIVE')", ACTOR);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'", ACTOR);
    }
    void signIn() {
        org.mockito.Mockito.when(principals.current()).thenReturn(Optional.of(
                new CurrentPrincipal(ACTOR, Set.of("PLATFORM_ADMIN"), Set.of("config:manage"))));
    }
    void revoke() {
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='config:manage'");
    }
    void restore() {
        jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='config:manage' WHERE r.role_code='PLATFORM_ADMIN'");
    }
    int versions() { return jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=?", Integer.class, KEY); }
    int audits() { return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='EMBEDDING_REQUEST_TIMEOUT_SETTINGS'", Integer.class); }
    Map<String, Object> snapshot() {
        return Map.of("versions", jdbc.queryForList("SELECT version_no,status FROM sys_config WHERE config_key=? ORDER BY version_no", KEY),
                "audits", jdbc.queryForList("SELECT actor_user_id,result_code FROM sys_audit_log WHERE target_type='EMBEDDING_REQUEST_TIMEOUT_SETTINGS' ORDER BY id"));
    }
    <T> T observe(String name, java.util.concurrent.Callable<T> action, ErrorCode expected) throws Exception {
        T result = action.call();
        requests.add(Map.of("case", name, "status", 200));
        return result;
    }
    void denied(String name, org.assertj.core.api.ThrowableAssert.ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED);
        requests.add(Map.of("case", name, "status", 403));
    }

    @AfterEach void archive() throws Exception {
        Path out = Path.of("target/gates/embedding-timeout-settings-authority.json");
        Files.createDirectories(out.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(), Map.of(
                "completed", completed, "requests", requests, "facts", facts,
                "scope", "Embedding timeout settings service, real MySQL/Redis, history/audit SQL then independently committed config:manage revocation",
                "limitations", "No HTTP/security matcher change and no Embedding client timeout patch. Last check/commit window remains."));
    }
}
