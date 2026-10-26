package com.example.smartmall.faq;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.knowledge.application.KnowledgeVersionDocumentService;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HexFormat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(properties = {"smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false"})
@AutoConfigureMockMvc
@Testcontainers
@org.springframework.test.annotation.DirtiesContext(classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
class AdminFaqIT {

    @Autowired private org.springframework.context.ApplicationContext tokenContext;
    @Autowired private javax.sql.DataSource faultDataSource;
    @Container private static final org.testcontainers.containers.GenericContainer<?> REDIS =
            new org.testcontainers.containers.GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);

    private static final long AUTHOR_ID = 99610001L;
    private static final long REVIEWER_ID = 99610002L;
    private static final long CATEGORY_ID = 99610003L;
    private static final long PRODUCT_ID = 99610004L;

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_admin_faq_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> "");
        registry.add("smart-mall.knowledge.index-worker.enabled", () -> false);
        registry.add("smart-mall.security.secrets.pii-encryption-key",
                () -> "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");
        registry.add("smart-mall.security.secrets.pii-hmac-key",
                () -> "YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        registry.add("management.health.redis.enabled", () -> false);
        registry.add("management.health.elasticsearch.enabled", () -> false);
        registry.add("spring.data.redis.repositories.enabled", () -> false);
        registry.add("springdoc.api-docs.enabled", () -> false);
    }

    @Autowired MockMvc mvc;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired KnowledgeVersionDocumentService documents;

    @BeforeEach
    void fixture() {
        jdbc.update("DELETE FROM sys_audit_log WHERE actor_user_id IN (?, ?)", AUTHOR_ID, REVIEWER_ID);
        jdbc.update("DELETE FROM ai_faq_version WHERE faq_id IN (SELECT id FROM ai_faq WHERE created_by = ?)", AUTHOR_ID);
        jdbc.update("DELETE FROM ops_index_job WHERE requested_by IN (?, ?)", AUTHOR_ID, REVIEWER_ID);
        jdbc.update("DELETE FROM ai_knowledge_chunk WHERE source_id IN (SELECT id FROM ai_knowledge_source WHERE created_by IN (?, ?))", AUTHOR_ID, REVIEWER_ID);
        jdbc.update("DELETE FROM ai_knowledge_version WHERE source_id IN (SELECT id FROM ai_knowledge_source WHERE created_by IN (?, ?))", AUTHOR_ID, REVIEWER_ID);
        jdbc.update("DELETE FROM ai_knowledge_source WHERE created_by IN (?, ?)", AUTHOR_ID, REVIEWER_ID);
        jdbc.update("DELETE FROM ai_faq WHERE created_by = ?", AUTHOR_ID);
        jdbc.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        jdbc.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        jdbc.update("DELETE FROM sys_user_role WHERE user_id IN (?, ?)", AUTHOR_ID, REVIEWER_ID);
        jdbc.update("DELETE FROM sys_user WHERE id IN (?, ?)", AUTHOR_ID, REVIEWER_ID);
        jdbc.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status) VALUES
                  (?, 'faq_author_it', 'not-a-login-secret', 'FAQ Author', 'ACTIVE'),
                  (?, 'faq_reviewer_it', 'not-a-login-secret', 'FAQ Reviewer', 'ACTIVE')
                """, AUTHOR_ID, REVIEWER_ID);
        for (long userId : new long[] {AUTHOR_ID, REVIEWER_ID}) {
            jdbc.update("INSERT INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = 'CUSTOMER_SERVICE'", userId);
            com.example.smartmall.test.TestAccessTokens.invalidateAuthorization(tokenContext, userId);
        }
        jdbc.update("INSERT INTO mall_category (id, category_code, name) VALUES (?, 'FAQ-IT-CAT', 'FAQ IT')",
                CATEGORY_ID);
        jdbc.update("""
                INSERT INTO mall_product
                    (id, product_no, category_id, title, created_by, updated_by)
                VALUES (?, 'FAQ-IT-PRODUCT', ?, 'FAQ product', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, AUTHOR_ID, AUTHOR_ID);
    }

    @Test
    void enforcesReviewSeparationAndAtomicallyEnqueuesInlineKnowledge() throws Exception {
        String createBody = """
                {"productId":"%d","title":"Returns","question":"Can I return it?",
                 "answer":"You can return it within seven days."}
                """.formatted(PRODUCT_ID);
        String createdBody = mvc.perform(post("/api/v1/admin/cs/faqs")
                        .with(actor(AUTHOR_ID)).contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.faq.version").value(0))
                .andExpect(jsonPath("$.data.versions[0].status").value("DRAFT"))
                .andReturn().getResponse().getContentAsString();
        JsonNode created = json.readTree(createdBody).path("data");
        String faqId = created.path("faq").path("id").asText();
        String versionId = created.path("versions").get(0).path("id").asText();

        mvc.perform(post("/api/v1/admin/cs/faqs/{faqId}/versions/{versionId}/submit", faqId, versionId)
                        .with(actor(AUTHOR_ID)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedFaqVersion\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.faq.version").value(1))
                .andExpect(jsonPath("$.data.versions[0].status").value("PENDING_REVIEW"));

        mvc.perform(post("/api/v1/admin/cs/faqs/{faqId}/versions/{versionId}/approve", faqId, versionId)
                        .with(actor(AUTHOR_ID)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedFaqVersion\":1}"))
                .andExpect(status().isConflict());

        String approvedBody = mvc.perform(post("/api/v1/admin/cs/faqs/{faqId}/versions/{versionId}/approve", faqId, versionId)
                        .with(actor(REVIEWER_ID)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedFaqVersion\":1}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.faq.faq.version").value(2))
                .andExpect(jsonPath("$.data.faq.versions[0].status").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.data.faq.versions[0].approvedBy").value(Long.toString(REVIEWER_ID)))
                .andExpect(jsonPath("$.data.faq.versions[0].knowledgeVersionStatus").value("UPLOADED"))
                .andExpect(jsonPath("$.data.faq.versions[0].indexJobStatus").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        JsonNode approved = json.readTree(approvedBody).path("data");
        long knowledgeVersionId = Long.parseLong(approved.path("knowledgeVersionId").asText());

        var row = jdbc.queryForMap("""
                SELECT file_id, inline_content, HEX(content_hash) AS hash_value
                FROM ai_knowledge_version WHERE id = ?
                """, knowledgeVersionId);
        assertThat(row.get("file_id")).isNull();
        assertThat(row.get("inline_content")).isEqualTo(
                "Question\nCan I return it?\n\nAnswer\nYou can return it within seven days.");
        assertThat((String) row.get("hash_value")).hasSize(64);
        assertThat(HexFormat.of().formatHex(documents.parseVersion(knowledgeVersionId)
                .pages().getFirst().text().getBytes())).isNotBlank();
        assertThat(documents.parseVersion(knowledgeVersionId).parserVersion())
                .isEqualTo("inline-text-v1");

        String audits = jdbc.queryForObject("""
                SELECT GROUP_CONCAT(CONCAT(COALESCE(before_json, ''), COALESCE(after_json, '')))
                FROM sys_audit_log WHERE actor_user_id IN (?, ?)
                """, String.class, AUTHOR_ID, REVIEWER_ID);
        assertThat(audits).doesNotContain("Can I return it", "seven days");

        mvc.perform(get("/api/v1/admin/cs/faqs/{faqId}", faqId).with(actor(REVIEWER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.faq.id").value(faqId))
                .andExpect(jsonPath("$.data.versions[0].indexJobStatus").value("PENDING"));
    }

    @Test
    void endpointsAreDenyByDefaultAndValidateFilters() throws Exception {
        mvc.perform(get("/api/v1/admin/cs/faqs")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/cs/faqs").with(jwt()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/cs/faqs").param("status", "ACTIVE")
                        .with(actor(REVIEWER_ID)))
                .andExpect(status().isBadRequest());
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor actor(long userId) {
        String bearer = com.example.smartmall.test.TestAccessTokens.bearerWithoutRoleClaims(tokenContext, userId);
        return request -> { request.addHeader("Authorization", bearer); return request; };
    }

    @Test
    void connectionLostBeforeApprovalAuditRollsBackKnowledgeAndAllowsVersionedRetry() throws Exception {
        String created = mvc.perform(post("/api/v1/admin/cs/faqs").with(actor(AUTHOR_ID))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                        {"productId":"%d","title":"Synthetic rollback FAQ","question":"Synthetic question?","answer":"Synthetic answer."}
                        """.formatted(PRODUCT_ID)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var data = json.readTree(created).path("data");
        String faq = data.path("faq").path("id").asText();
        String version = data.path("versions").get(0).path("id").asText();
        mvc.perform(post("/api/v1/admin/cs/faqs/{id}/versions/{version}/submit", faq, version)
                        .with(actor(AUTHOR_ID)).contentType(MediaType.APPLICATION_JSON).content("{\"expectedFaqVersion\":0}"))
                .andExpect(status().isOk());
        var armed = new java.util.concurrent.atomic.AtomicBoolean(true);
        org.mockito.Mockito.doAnswer(call -> {
            if (armed.compareAndSet(true, false)) {
                assertThat(jdbc.queryForObject("SELECT version FROM ai_faq WHERE id = ?", Integer.class, faq)).isEqualTo(2);
                assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE requested_by = ?", Integer.class, REVIEWER_ID)).isEqualTo(1);
                assertThat(jdbc.queryForObject("SELECT knowledge_version_id IS NOT NULL FROM ai_faq_version WHERE id = ?", Boolean.class, version)).isTrue();
                com.example.smartmall.test.MySqlTransactionDisconnect.killCurrentTransaction(jdbc, faultDataSource);
            }
            return call.callRealMethod();
        }).when(jdbc).update(org.mockito.ArgumentMatchers.contains("INSERT INTO sys_audit_log"), org.mockito.ArgumentMatchers.any(Object[].class));
        var response = mvc.perform(post("/api/v1/admin/cs/faqs/{id}/versions/{version}/approve", faq, version)
                        .with(actor(REVIEWER_ID)).contentType(MediaType.APPLICATION_JSON).content("{\"expectedFaqVersion\":1}"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("ERR-009"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Retry-After", "1"))
                .andReturn().getResponse().getContentAsString();
        assertThat(armed).isFalse();
        assertThat(response).doesNotContain("jdbc:mysql", "smart_mall_test", "Synthetic question", "Synthetic answer");
        assertThat(jdbc.queryForObject("SELECT version FROM ai_faq WHERE id = ?", Integer.class, faq)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT approved_by IS NULL AND knowledge_version_id IS NULL AND status = 'PENDING_REVIEW' FROM ai_faq_version WHERE id = ?", Boolean.class, version)).isTrue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_source WHERE created_by = ?", Integer.class, REVIEWER_ID)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE requested_by = ?", Integer.class, REVIEWER_ID)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code = 'FAQ_REVIEW_APPROVED' AND actor_user_id = ?", Integer.class, REVIEWER_ID)).isZero();
        mvc.perform(post("/api/v1/admin/cs/faqs/{id}/versions/{version}/approve", faq, version)
                        .with(actor(REVIEWER_ID)).contentType(MediaType.APPLICATION_JSON).content("{\"expectedFaqVersion\":1}"))
                .andExpect(status().isAccepted());
        mvc.perform(post("/api/v1/admin/cs/faqs/{id}/versions/{version}/approve", faq, version)
                        .with(actor(REVIEWER_ID)).contentType(MediaType.APPLICATION_JSON).content("{\"expectedFaqVersion\":1}"))
                .andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_source WHERE created_by = ?", Integer.class, REVIEWER_ID)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE requested_by = ?", Integer.class, REVIEWER_ID)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code = 'FAQ_REVIEW_APPROVED' AND actor_user_id = ?", Integer.class, REVIEWER_ID)).isEqualTo(1);
    }
}
