package com.example.smartmall.knowledge;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.test.JwtTestKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(properties={
 "smart-mall.search.product-worker.enabled=false","smart-mall.search.product-rebuild.enabled=false",
 "smart-mall.search.product-cleanup.enabled=false","smart-mall.knowledge.index-worker.enabled=false",
 "smart-mall.rag.recovery.enabled=false","smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
 "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic",
 "smart-mall.infrastructure.minio.secret-key=synthetic-secret","smart-mall.chat.base-url=","smart-mall.chat.api-key=",
 "smart-mall.embedding.base-url=","smart-mall.embedding.api-key=","spring.elasticsearch.uris=http://127.0.0.1:1"})
@AutoConfigureMockMvc
@Testcontainers
class AdminKnowledgeSourceIT {

    private static final long USER_ID = 99500001L;
    private static final long SOURCE_ID = 99500002L;
    private static final long FILE_ID = 99500003L;
    private static final long VERSION_ID = 99500004L;
    private static final long CATEGORY_ID = 99500005L;
    private static final long PRODUCT_ID = 99500006L;

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_admin_knowledge_source_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", () -> "127.0.0.1");
        registry.add("spring.data.redis.port", () -> 1);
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

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void insertFixture() {
        jdbcTemplate.update("DELETE FROM sys_audit_log WHERE actor_user_id=?",USER_ID);
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id=?",USER_ID);
        jdbcTemplate.update("DELETE FROM ai_knowledge_source WHERE source_code LIKE 'IT-CREATE-%'");
        jdbcTemplate.update("DELETE FROM ai_knowledge_version WHERE id = ?", VERSION_ID);
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id = ?", FILE_ID);
        jdbcTemplate.update("DELETE FROM ai_knowledge_source WHERE id = ?", SOURCE_ID);
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", USER_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, ?, ?, 'ACTIVE')
                """, USER_ID, "knowledge_it_user", "not-a-login-secret", "Knowledge IT");
        jdbcTemplate.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",USER_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_category (id, category_code, name)
                VALUES (?, 'IT-KNOWLEDGE-CATEGORY', 'Test category')
                """, CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                    (id, product_no, category_id, title, created_by, updated_by)
                VALUES (?, 'IT-KNOWLEDGE-PRODUCT', ?, 'Test product', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, USER_ID, USER_ID);
        jdbcTemplate.update("""
                INSERT INTO ai_knowledge_source
                    (id, source_code, product_id, source_type, title, description,
                     status, created_by, version)
                VALUES (?, ?, NULL, 'MANUAL', ?, ?, 'ENABLED', ?, 0)
                """, SOURCE_ID, "KNOWLEDGE-IT-SOURCE", "Test source", "Test source", USER_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                    (id, bucket, object_key, original_name, content_type, size_bytes,
                     sha256, biz_type, status, created_by)
                VALUES (?, 'smart-mall-test', ?, 'knowledge.pdf', 'application/pdf', 32,
                        UNHEX(SHA2('knowledge-version-it', 256)), 'KNOWLEDGE', 'ACTIVE', ?)
                """, FILE_ID, "knowledge/" + FILE_ID + ".pdf", USER_ID);
        jdbcTemplate.update("""
                INSERT INTO ai_knowledge_version
                    (id, source_id, version_no, file_id, content_hash, status,
                     parser_version, page_count, char_count, chunk_count)
                VALUES (?, ?, 1, ?, UNHEX(SHA2('knowledge-version-content', 256)),
                        'ACTIVE', 'parser-it-1', 3, 486, 2)
                """, VERSION_ID, SOURCE_ID, FILE_ID);
    }

    @Test
    void listIsDenyByDefaultAndRequiresKnowledgePermission() throws Exception {
        mockMvc.perform(get("/api/v1/admin/knowledge/sources"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/admin/knowledge/sources").with(jwt()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/knowledge/sources")
                        .with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(SOURCE_ID)))
                .andExpect(jsonPath("$.data.items[0].status").value("ENABLED"));
    }

    @Test
    void invalidFilterIsRejectedBeforeQuery() throws Exception {
                mockMvc.perform(get("/api/v1/admin/knowledge/sources")
                        .param("status", "ACTIVE")
                        .with(manager()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void versionListRequiresPermissionAndReturnsActiveVersionFacts() throws Exception {
        mockMvc.perform(get("/api/v1/admin/knowledge/versions").param("sourceId", Long.toString(SOURCE_ID)))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/admin/knowledge/versions")
                        .param("sourceId", Long.toString(SOURCE_ID))
                        .with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(VERSION_ID)))
                .andExpect(jsonPath("$.data.items[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.items[0].chunkCount").value(2))
                .andExpect(jsonPath("$.data.items[0].contentHash").value(
                        "bed99f96c4861586cf80e8cdc40486fef5c83302763b445d7b0b3dcf3857c64a"));
    }

    @Test
    void knowledgeFileReceptionRequiresAuthentication() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "guide.pdf", "application/pdf", "%PDF-1.7".getBytes());

        mockMvc.perform(multipart("/api/v1/admin/knowledge/sources/" + SOURCE_ID + "/versions")
                        .file(file))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createRequiresAuthenticationAndPermission() throws Exception {
        String body = createBody("IT-CREATE-AUTH", null);
        mockMvc.perform(post("/api/v1/admin/knowledge/sources")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/admin/knowledge/sources")
                        .with(jwt().jwt(token -> token.subject(Long.toString(USER_ID))))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    void createsSourceBoundToExistingProductAndRecordsActor() throws Exception {
        mockMvc.perform(post("/api/v1/admin/knowledge/sources")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("it-create-product", Long.toString(PRODUCT_ID))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.sourceCode").value("IT-CREATE-PRODUCT"))
                .andExpect(jsonPath("$.data.productId").value(Long.toString(PRODUCT_ID)))
                .andExpect(jsonPath("$.data.status").value("ENABLED"))
                .andExpect(jsonPath("$.data.versionCount").value(0));
        Long actor = jdbcTemplate.queryForObject(
                "SELECT created_by FROM ai_knowledge_source WHERE source_code = ?",
                Long.class, "IT-CREATE-PRODUCT");
        org.assertj.core.api.Assertions.assertThat(actor).isEqualTo(USER_ID);
    }

    @Test
    void duplicateCodeIsConflictEvenAfterSoftDelete() throws Exception {
        jdbcTemplate.update("UPDATE ai_knowledge_source SET deleted_at = CURRENT_TIMESTAMP(3) WHERE id = ?",
                SOURCE_ID);
        mockMvc.perform(post("/api/v1/admin/knowledge/sources")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("KNOWLEDGE-IT-SOURCE", null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));
    }

    @Test
    void rejectsMissingProductAndInvalidFields() throws Exception {
        mockMvc.perform(post("/api/v1/admin/knowledge/sources")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("IT-CREATE-MISSING", "999999999")))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/admin/knowledge/sources")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("IT-CREATE-INVALID", "not-an-id")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/admin/knowledge/sources")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceCode\":\"IT-CREATE-BAD\",\"sourceType\":\"UNSUPPORTED\",\"title\":\"Test\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void detailRequiresPermissionAndReturnsVersionFacts() throws Exception {
        String url = "/api/v1/admin/knowledge/sources/" + SOURCE_ID;
        mockMvc.perform(get(url)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(url)
                        .with(jwt().jwt(token -> token.subject(Long.toString(USER_ID)))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(url).with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sourceCode").value("KNOWLEDGE-IT-SOURCE"))
                .andExpect(jsonPath("$.data.versionCount").value(1))
                .andExpect(jsonPath("$.data.activeVersionNo").value(1));
    }

    @Test
    void detailHidesSoftDeletedSourceAndRejectsInvalidId() throws Exception {
        jdbcTemplate.update("UPDATE ai_knowledge_source SET deleted_at = CURRENT_TIMESTAMP(3) WHERE id = ?",
                SOURCE_ID);
        mockMvc.perform(get("/api/v1/admin/knowledge/sources/" + SOURCE_ID).with(manager()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/admin/knowledge/sources/not-an-id").with(manager()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void productBindingUsesOptimisticVersionAndSupportsUnbinding() throws Exception {
        jdbcTemplate.update("DELETE FROM ai_knowledge_version WHERE id = ?", VERSION_ID);
        String url = "/api/v1/admin/knowledge/sources/" + SOURCE_ID + "/product";
        mockMvc.perform(put(url).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":\"" + PRODUCT_ID + "\",\"version\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.productId").value(Long.toString(PRODUCT_ID)))
                .andExpect(jsonPath("$.data.version").value(1));
        mockMvc.perform(put(url).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":null,\"version\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.productId").doesNotExist())
                .andExpect(jsonPath("$.data.version").value(2));
        mockMvc.perform(put(url).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":\"" + PRODUCT_ID + "\",\"version\":1}"))
                .andExpect(status().isConflict());
    }

    @Test
    void productBindingRejectsMissingProduct() throws Exception {
        jdbcTemplate.update("DELETE FROM ai_knowledge_version WHERE id = ?", VERSION_ID);
        mockMvc.perform(put("/api/v1/admin/knowledge/sources/" + SOURCE_ID + "/product")
                        .with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":\"999999999\",\"version\":0}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void productBindingRejectsSourceWithReceivedVersion() throws Exception {
        mockMvc.perform(put("/api/v1/admin/knowledge/sources/" + SOURCE_ID + "/product")
                        .with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":\"" + PRODUCT_ID + "\",\"version\":0}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ERR-007"));
    }

    @Test
    void productBindingRequiresPermissionAndExplicitProductField() throws Exception {
        String url = "/api/v1/admin/knowledge/sources/" + SOURCE_ID + "/product";
        mockMvc.perform(put(url).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":null,\"version\":0}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put(url)
                        .with(jwt().jwt(token -> token.subject(Long.toString(USER_ID))))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":null,\"version\":0}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(url).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void metadataUpdateUsesVersionAndNormalizesValuesBeforeFirstVersion() throws Exception {
        jdbcTemplate.update("DELETE FROM ai_knowledge_version WHERE id = ?", VERSION_ID);
        String url = "/api/v1/admin/knowledge/sources/" + SOURCE_ID;
        mockMvc.perform(patch(url).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceType\":\"faq\",\"title\":\"  Updated title  \","
                                + "\"description\":\"  Updated description \",\"version\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sourceType").value("FAQ"))
                .andExpect(jsonPath("$.data.title").value("Updated title"))
                .andExpect(jsonPath("$.data.version").value(1));
        mockMvc.perform(patch(url).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceType\":\"MANUAL\",\"title\":\"Again\","
                                + "\"description\":null,\"version\":0}"))
                .andExpect(status().isConflict());
    }

    @Test
    void metadataUpdateIsBlockedAfterVersionAndRejectsInvalidPayload() throws Exception {
        String url = "/api/v1/admin/knowledge/sources/" + SOURCE_ID;
        mockMvc.perform(patch(url).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceType\":\"FAQ\",\"title\":\"Updated\","
                                + "\"description\":null,\"version\":0}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ERR-007"));
        jdbcTemplate.update("DELETE FROM ai_knowledge_version WHERE id = ?", VERSION_ID);
        mockMvc.perform(patch(url).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceType\":\"UNSUPPORTED\",\"title\":\"Updated\","
                                + "\"description\":null,\"version\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void metadataUpdateRequiresPermissionAndExplicitDescription() throws Exception {
        String url = "/api/v1/admin/knowledge/sources/" + SOURCE_ID;
        String body = "{\"sourceType\":\"MANUAL\",\"title\":\"Updated\","
                + "\"description\":null,\"version\":0}";
        mockMvc.perform(patch(url).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch(url)
                        .with(jwt().jwt(token -> token.subject(Long.toString(USER_ID))))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        jdbcTemplate.update("DELETE FROM ai_knowledge_version WHERE id = ?", VERSION_ID);
        mockMvc.perform(patch(url).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceType\":\"MANUAL\",\"title\":\"Updated\",\"version\":0}"))
                .andExpect(status().isBadRequest());
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor manager() {
        return jwt().jwt(token -> token.subject(Long.toString(USER_ID)))
                .authorities(new SimpleGrantedAuthority("knowledge:manage"));
    }

    private String createBody(String code, String productId) {
        String binding = productId == null ? "null" : "\"" + productId + "\"";
        return """
                {"sourceCode":"%s","productId":%s,"sourceType":"MANUAL","title":"Test source"}
                """.formatted(code, binding);
    }
}
