package com.example.smartmall.integration;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.test.JwtTestKeys;
import java.nio.file.Path;
import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/** HTTP authorization and response contract for B05 product index jobs. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ProductIndexJobIT {

    private static final long EVENT_ID = 88981001L;
    private static final long JOB_ID = 88981002L;
    private static final long PRODUCT_ID = 88010001L;
    private static final String ENCRYPTION_KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static final String HMAC_KEY = "YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_product_job_api_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password")
            .withCommand("--log-bin-trust-function-creators=1");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", () -> "127.0.0.1");
        registry.add("spring.data.redis.port", () -> 1);
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        registry.add("management.health.redis.enabled", () -> false);
        registry.add("management.health.elasticsearch.enabled", () -> false);
        registry.add("spring.data.redis.repositories.enabled", () -> false);
        registry.add("springdoc.api-docs.enabled", () -> false);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void seedFixture() throws Exception {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history", Integer.class) == 0) {
            Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                    .locations("classpath:db/migration").placeholderReplacement(false)
                    .cleanDisabled(true).load().migrate();
        }
        if (jdbc.queryForObject("SELECT COUNT(*) FROM mall_product WHERE id = ?", Integer.class,
                PRODUCT_ID) == 0) {
            try (var connection = DriverManager.getConnection(
                    MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
                ScriptUtils.executeSqlScript(connection,
                        new FileSystemResource(Path.of("../deploy/seed/catalog-demo.sql")));
            }
        }
        jdbc.update("DELETE FROM ops_index_job WHERE id = ?", JOB_ID);
        jdbc.update("DELETE FROM ops_outbox_event WHERE id = ?", EVENT_ID);
        jdbc.update("""
                INSERT INTO ops_outbox_event
                  (id, event_id, aggregate_type, aggregate_id, aggregate_version, event_type,
                   payload_json, status, retry_count)
                VALUES (?, '01K80000000000000000000002', 'PRODUCT', ?, 100,
                        'PRODUCT_UPSERT', JSON_OBJECT(), 'DEAD', 1)
                """, EVENT_ID, PRODUCT_ID);
        jdbc.update("""
                INSERT INTO ops_index_job
                  (id, job_no, idempotency_key, job_type, product_id, outbox_event_id,
                   stage, status, progress_percent, retry_count, max_retry, target_version,
                   error_code)
                VALUES (?, 'PI-PRODUCT-API-IT', UNHEX(SHA2('product-job-api-it', 256)),
                        'PRODUCT_UPSERT', ?, ?, 'WRITE_ES', 'FAILED', 70, 1, 3, 100,
                        'INDEX_UNAVAILABLE')
                """, JOB_ID, PRODUCT_ID, EVENT_ID);
    }

    @Test
    void protectsListAndRetryWithAuthenticationAndPermission() throws Exception {
        mockMvc.perform(get("/api/v1/admin/catalog/index-jobs"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/catalog/index-jobs").with(jwt()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/catalog/index-jobs")
                        .param("productId", Long.toString(PRODUCT_ID))
                        .with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].jobType").value("PRODUCT_UPSERT"))
                .andExpect(jsonPath("$.data.items[0].errorCode").value("INDEX_UNAVAILABLE"))
                .andExpect(jsonPath("$.data.items[0].errorMessage")
                        .value("Search index service is currently unavailable."));
        mockMvc.perform(get("/api/v1/admin/catalog/index-jobs/" + JOB_ID)
                        .with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(Long.toString(JOB_ID)))
                .andExpect(jsonPath("$.data.targetVersion").value("100"));
    }

    @Test
    void acceptsEligibleRetryAndReturns202WithoutSensitiveDetails() throws Exception {
        mockMvc.perform(post("/api/v1/admin/catalog/index-jobs/" + JOB_ID + "/retry")
                        .with(manager()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.jobId").value(Long.toString(JOB_ID)))
                .andExpect(jsonPath("$.data.status").value("RETRY_WAIT"))
                .andExpect(jsonPath("$.data.nextRetryAt").exists())
                .andExpect(jsonPath("$.data.apiKey").doesNotExist())
                .andExpect(jsonPath("$.data.stackTrace").doesNotExist());
    }

    @Test
    void rejectsInvalidFilterAndExhaustedRetryBudget() throws Exception {
        mockMvc.perform(get("/api/v1/admin/catalog/index-jobs")
                        .param("status", "INDEXING").with(manager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));
        jdbc.update("UPDATE ops_index_job SET retry_count = max_retry WHERE id = ?", JOB_ID);
        mockMvc.perform(post("/api/v1/admin/catalog/index-jobs/" + JOB_ID + "/retry")
                        .with(manager()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor manager() {
        return jwt().authorities(new SimpleGrantedAuthority("index-job:manage"));
    }
}
