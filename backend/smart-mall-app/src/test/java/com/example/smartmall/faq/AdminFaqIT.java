// 声明FAQ 问答与审核流程所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.faq;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 jwt：使用认证、授权、密码散列或 JWT 能力。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 引入 get：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 引入 post：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
// 引入 jsonPath：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 status：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入 KnowledgeVersionDocumentService：相关业务模块提供的类型或工具。
import com.example.smartmall.knowledge.application.KnowledgeVersionDocumentService;
// 引入 JwtTestKeys：相关业务模块提供的类型或工具。
import com.example.smartmall.test.JwtTestKeys;
// 引入 JsonNode：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 ObjectMapper：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 HexFormat：使用集合、可选值、编码及文本工具。
import java.util.HexFormat;
// 引入 BeforeEach：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.BeforeEach;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 Autowired：注入依赖或配置值。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 AutoConfigureMockMvc：加载 Spring Boot 测试配置。
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
// 引入 SpringBootTest：加载 Spring Boot 测试配置。
import org.springframework.boot.test.context.SpringBootTest;
// 引入 MediaType：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.MediaType;
// 引入 JdbcTemplate：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 SimpleGrantedAuthority：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.core.authority.SimpleGrantedAuthority;
// 引入 DynamicPropertyRegistry：构造 Spring 测试上下文或模拟 HTTP 请求。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入 DynamicPropertySource：构造 Spring 测试上下文或模拟 HTTP 请求。
import org.springframework.test.context.DynamicPropertySource;
// 引入 MockMvc：构造 Spring 测试上下文或模拟 HTTP 请求。
import org.springframework.test.web.servlet.MockMvc;
// 引入 MySQLContainer：声明集成测试依赖的容器设施。
import org.testcontainers.containers.MySQLContainer;
// 引入 Container：声明集成测试依赖的容器设施。
import org.testcontainers.junit.jupiter.Container;
// 引入 Testcontainers：声明集成测试依赖的容器设施。
import org.testcontainers.junit.jupiter.Testcontainers;
// 引入 DockerImageName：声明集成测试依赖的容器设施。
import org.testcontainers.utility.DockerImageName;

// 将下方场景注册为自动化测试。
@SpringBootTest(properties = {"smart-mall.rag.recovery.enabled=false",
        // 传入约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false"})
// 通过该注解声明框架绑定、测试配置或映射规则。
@AutoConfigureMockMvc
// 为集成测试管理外部依赖容器的生命周期。
@Testcontainers
// 通过该注解声明框架绑定、测试配置或映射规则。
@org.springframework.test.annotation.DirtiesContext(classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
// 覆盖FAQ 问答与审核流程的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AdminFaqIT {

    // 由 Spring 注入构造器或测试需要的依赖实例。
    @Autowired private org.springframework.context.ApplicationContext tokenContext;
    // 由 Spring 注入构造器或测试需要的依赖实例。
    @Autowired private javax.sql.DataSource faultDataSource;
    // 声明测试所使用的容器依赖。
    @Container private static final org.testcontainers.containers.GenericContainer<?> REDIS =
            // 传入GenericContainer对象，对应上方调用或结果构造中的参数。
            new org.testcontainers.containers.GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);

    // 约定 AUTHOR_ID：FAQ 问答与审核流程使用的固定参数，集中约束 AUTHOR_ID 的取值。
    private static final long AUTHOR_ID = 99610001L;
    // 约定 REVIEWER_ID：FAQ 问答与审核流程使用的固定参数，集中约束 REVIEWER_ID 的取值。
    private static final long REVIEWER_ID = 99610002L;
    // 约定 CATEGORY_ID：FAQ 问答与审核流程使用的固定参数，集中约束 CATEGORY_ID 的取值。
    private static final long CATEGORY_ID = 99610003L;
    // 约定 PRODUCT_ID：FAQ 问答与审核流程使用的固定参数，集中约束 PRODUCT_ID 的取值。
    private static final long PRODUCT_ID = 99610004L;

    // 声明测试所使用的容器依赖。
    @Container
    // 约定 MYSQL：复用本业务的基础查询或授权 SQL 片段。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 传入DockerImageName经 parse 处理得到的业务值，对应上方调用或结果构造中的参数。
            DockerImageName.parse("mysql:8.0.36"))
            // 指定当前集成测试独立使用的数据库名。
            .withDatabaseName("smart_mall_admin_faq_it")
            // 设置仅用于测试容器的合成数据库用户名。
            .withUsername("smart_mall_test")
            // 设置仅用于测试容器的合成数据库密码。
            .withPassword("smart_mall_test_password");

    // 通过该注解声明框架绑定、测试配置或映射规则。
    @DynamicPropertySource
    // 注册当前集成测试的动态配置属性。
    static void properties(DynamicPropertyRegistry registry) {
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("spring.datasource.username", MYSQL::getUsername);
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("spring.datasource.password", MYSQL::getPassword);
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("spring.data.redis.host", REDIS::getHost);
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("spring.data.redis.password", () -> "");
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("smart-mall.knowledge.index-worker.enabled", () -> false);
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("smart-mall.security.secrets.pii-encryption-key",
                // 传入按当前业务参数计算或拼接得到的值，对应上方调用或结果构造中的参数。
                () -> "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("smart-mall.security.secrets.pii-hmac-key",
                // 传入按当前业务参数计算或拼接得到的值，对应上方调用或结果构造中的参数。
                () -> "YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("management.health.redis.enabled", () -> false);
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("management.health.elasticsearch.enabled", () -> false);
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("spring.data.redis.repositories.enabled", () -> false);
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("springdoc.api-docs.enabled", () -> false);
    }

    // 由 Spring 注入构造器或测试需要的依赖实例。
    @Autowired MockMvc mvc;
    // 通过该注解声明框架绑定、测试配置或映射规则。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean JdbcTemplate jdbc;
    // 由 Spring 注入构造器或测试需要的依赖实例。
    @Autowired ObjectMapper json;
    // 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
    @Autowired KnowledgeVersionDocumentService documents;

    // 每个用例运行前准备独立的测试前置条件。
    @BeforeEach
    // 构造当前场景共用的合成数据。
    void fixture() {
        // 按条件删除审计日志关联记录；动态值通过参数绑定传入。
        jdbc.update("DELETE FROM sys_audit_log WHERE actor_user_id IN (?, ?)", AUTHOR_ID, REVIEWER_ID);
        // 按条件删除FAQ 问答版本、FAQ 主记录关联记录；动态值通过参数绑定传入。
        jdbc.update("DELETE FROM ai_faq_version WHERE faq_id IN (SELECT id FROM ai_faq WHERE created_by = ?)", AUTHOR_ID);
        // 按条件删除索引任务关联记录；动态值通过参数绑定传入。
        jdbc.update("DELETE FROM ops_index_job WHERE requested_by IN (?, ?)", AUTHOR_ID, REVIEWER_ID);
        // 按条件删除ai_knowledge_chunk、知识来源关联记录；动态值通过参数绑定传入。
        jdbc.update("DELETE FROM ai_knowledge_chunk WHERE source_id IN (SELECT id FROM ai_knowledge_source WHERE created_by IN (?, ?))", AUTHOR_ID, REVIEWER_ID);
        // 按条件删除知识版本、知识来源关联记录；动态值通过参数绑定传入。
        jdbc.update("DELETE FROM ai_knowledge_version WHERE source_id IN (SELECT id FROM ai_knowledge_source WHERE created_by IN (?, ?))", AUTHOR_ID, REVIEWER_ID);
        // 按条件删除知识来源关联记录；动态值通过参数绑定传入。
        jdbc.update("DELETE FROM ai_knowledge_source WHERE created_by IN (?, ?)", AUTHOR_ID, REVIEWER_ID);
        // 按条件删除FAQ 主记录关联记录；动态值通过参数绑定传入。
        jdbc.update("DELETE FROM ai_faq WHERE created_by = ?", AUTHOR_ID);
        // 按条件删除商品关联记录；动态值通过参数绑定传入。
        jdbc.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        // 按条件删除mall_category关联记录；动态值通过参数绑定传入。
        jdbc.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        // 按条件删除用户角色关联关联记录；动态值通过参数绑定传入。
        jdbc.update("DELETE FROM sys_user_role WHERE user_id IN (?, ?)", AUTHOR_ID, REVIEWER_ID);
        // 按条件删除用户关联记录；动态值通过参数绑定传入。
        jdbc.update("DELETE FROM sys_user WHERE id IN (?, ?)", AUTHOR_ID, REVIEWER_ID);
        // 向用户写入记录；动态值通过参数绑定传入。
        jdbc.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status) VALUES
                  (?, 'faq_author_it', 'not-a-login-secret', 'FAQ Author', 'ACTIVE'),
                  (?, 'faq_reviewer_it', 'not-a-login-secret', 'FAQ Reviewer', 'ACTIVE')
                """, AUTHOR_ID, REVIEWER_ID);
        // 逐项处理long对象，使每条记录遵循相同业务规则。
        for (long userId : new long[] {AUTHOR_ID, REVIEWER_ID}) {
            // 向用户角色关联、角色写入记录；动态值通过参数绑定传入。
            jdbc.update("INSERT INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = 'CUSTOMER_SERVICE'", userId);
            // 使本测试用户的授权缓存失效，确保下一次请求读取当前数据库授权。
            com.example.smartmall.test.TestAccessTokens.invalidateAuthorization(tokenContext, userId);
        }
        // 向mall_category写入记录；动态值通过参数绑定传入。
        jdbc.update("INSERT INTO mall_category (id, category_code, name) VALUES (?, 'FAQ-IT-CAT', 'FAQ IT')",
                // 向上方调用传入CATEGORY_ID。
                CATEGORY_ID);
        // 向商品写入记录；动态值通过参数绑定传入。
        jdbc.update("""
                INSERT INTO mall_product
                    (id, product_no, category_id, title, created_by, updated_by)
                VALUES (?, 'FAQ-IT-PRODUCT', ?, 'FAQ product', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, AUTHOR_ID, AUTHOR_ID);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 enforcesReviewSeparationAndAtomicallyEnqueuesInlineKnowledge：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void enforcesReviewSeparationAndAtomicallyEnqueuesInlineKnowledge() throws Exception {
        // 查询当前业务数据；动态值通过参数绑定传入。
        String createBody = """
                {"productId":"%d","title":"Returns","question":"Can I return it?",
                 "answer":"You can return it within seven days."}
                """.formatted(PRODUCT_ID);
        // 取得按当前业务参数计算或拼接得到的值，保存为createdBody供后续使用。
        String createdBody = mvc.perform(post("/api/v1/admin/cs/faqs")
                        // 为模拟 HTTP 请求附加当前场景的认证或请求处理器。
                        .with(actor(AUTHOR_ID)).contentType(MediaType.APPLICATION_JSON)
                        // 将本场景 JSON 数据写入 HTTP 请求体。
                        .content(createBody))
                // 断言 HTTP 状态为 201 创建成功。
                .andExpect(status().isCreated())
                // 核对响应 JSON 字段 $.data.faq.version符合本场景的公开协议。
                .andExpect(jsonPath("$.data.faq.version").value(0))
                // 核对响应 JSON 字段 $.data.versions[0].status符合本场景的公开协议。
                .andExpect(jsonPath("$.data.versions[0].status").value("DRAFT"))
                // 取得模拟请求响应，供后续提取资源 ID、令牌或检查响应内容。
                .andReturn().getResponse().getContentAsString();
        // 取得JSON 文本解析出的树节点，保存为created供后续使用。
        JsonNode created = json.readTree(createdBody).path("data");
        // 取得created经 path 处理得到的业务值，保存为FAQ ID供后续使用。
        String faqId = created.path("faq").path("id").asText();
        // 取得created经 path 处理得到的业务值，保存为版本 ID供后续使用。
        String versionId = created.path("versions").get(0).path("id").asText();

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mvc.perform(post("/api/v1/admin/cs/faqs/{faqId}/versions/{versionId}/submit", faqId, versionId)
                        // 为模拟 HTTP 请求附加当前场景的认证或请求处理器。
                        .with(actor(AUTHOR_ID)).contentType(MediaType.APPLICATION_JSON)
                        // 将本场景 JSON 数据写入 HTTP 请求体。
                        .content("{\"expectedFaqVersion\":0}"))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.faq.version符合本场景的公开协议。
                .andExpect(jsonPath("$.data.faq.version").value(1))
                // 核对响应 JSON 字段 $.data.versions[0].status符合本场景的公开协议。
                .andExpect(jsonPath("$.data.versions[0].status").value("PENDING_REVIEW"));

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mvc.perform(post("/api/v1/admin/cs/faqs/{faqId}/versions/{versionId}/approve", faqId, versionId)
                        // 为模拟 HTTP 请求附加当前场景的认证或请求处理器。
                        .with(actor(AUTHOR_ID)).contentType(MediaType.APPLICATION_JSON)
                        // 将本场景 JSON 数据写入 HTTP 请求体。
                        .content("{\"expectedFaqVersion\":1}"))
                // 断言 HTTP 状态为 409 状态冲突。
                .andExpect(status().isConflict());

        // 取得按当前业务参数计算或拼接得到的值，保存为approvedBody供后续使用。
        String approvedBody = mvc.perform(post("/api/v1/admin/cs/faqs/{faqId}/versions/{versionId}/approve", faqId, versionId)
                        // 为模拟 HTTP 请求附加当前场景的认证或请求处理器。
                        .with(actor(REVIEWER_ID)).contentType(MediaType.APPLICATION_JSON)
                        // 将本场景 JSON 数据写入 HTTP 请求体。
                        .content("{\"expectedFaqVersion\":1}"))
                // 断言 HTTP 状态为 202 已受理。
                .andExpect(status().isAccepted())
                // 核对响应 JSON 字段 $.data.faq.faq.version符合本场景的公开协议。
                .andExpect(jsonPath("$.data.faq.faq.version").value(2))
                // 核对响应 JSON 字段 $.data.faq.versions[0].status符合本场景的公开协议。
                .andExpect(jsonPath("$.data.faq.versions[0].status").value("PENDING_REVIEW"))
                // 核对响应 JSON 字段 $.data.faq.versions[0].approvedBy符合本场景的公开协议。
                .andExpect(jsonPath("$.data.faq.versions[0].approvedBy").value(Long.toString(REVIEWER_ID)))
                // 核对响应 JSON 字段 $.data.faq.versions[0].knowledgeVersionStatus符合本场景的公开协议。
                .andExpect(jsonPath("$.data.faq.versions[0].knowledgeVersionStatus").value("UPLOADED"))
                // 核对响应 JSON 字段 $.data.faq.versions[0].indexJobStatus符合本场景的公开协议。
                .andExpect(jsonPath("$.data.faq.versions[0].indexJobStatus").value("PENDING"))
                // 取得模拟请求响应，供后续提取资源 ID、令牌或检查响应内容。
                .andReturn().getResponse().getContentAsString();
        // 取得JSON 文本解析出的树节点，保存为approved供后续使用。
        JsonNode approved = json.readTree(approvedBody).path("data");
        // 取得Long经 parseLong 处理得到的业务值，保存为知识版本 ID供后续使用。
        long knowledgeVersionId = Long.parseLong(approved.path("knowledgeVersionId").asText());

        // 查询知识版本；动态值通过参数绑定传入。
        var row = jdbc.queryForMap("""
                SELECT file_id, inline_content, HEX(content_hash) AS hash_value
                FROM ai_knowledge_version WHERE id = ?
                """, knowledgeVersionId);
        // 断言可选字段保持为空，未泄露或生成不应出现的数据。
        assertThat(row.get("file_id")).isNull();
        // 断言实际值等于预期 ，核对当前场景的业务结果。
        assertThat(row.get("inline_content")).isEqualTo(
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "Question\nCan I return it?\n\nAnswer\nYou can return it within seven days.");
        // 断言集合条数符合当前分页、历史或过滤场景。
        assertThat((String) row.get("hash_value")).hasSize(64);
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(HexFormat.of().formatHex(documents.parseVersion(knowledgeVersionId)
                // 向上方调用传入已确认非空的集合首条或末条记录。
                .pages().getFirst().text().getBytes())).isNotBlank();
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(documents.parseVersion(knowledgeVersionId).parserVersion())
                // 断言实际值等于预期 "inline-text-v1"，核对当前场景的业务结果。
                .isEqualTo("inline-text-v1");

        // 查询审计日志；动态值通过参数绑定传入。
        String audits = jdbc.queryForObject("""
                SELECT GROUP_CONCAT(CONCAT(COALESCE(before_json, ''), COALESCE(after_json, '')))
                FROM sys_audit_log WHERE actor_user_id IN (?, ?)
                """, String.class, AUTHOR_ID, REVIEWER_ID);
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(audits).doesNotContain("Can I return it", "seven days");

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mvc.perform(get("/api/v1/admin/cs/faqs/{faqId}", faqId).with(actor(REVIEWER_ID)))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.faq.id符合本场景的公开协议。
                .andExpect(jsonPath("$.data.faq.id").value(faqId))
                // 核对响应 JSON 字段 $.data.versions[0].indexJobStatus符合本场景的公开协议。
                .andExpect(jsonPath("$.data.versions[0].indexJobStatus").value("PENDING"));
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 endpointsAreDenyByDefaultAndValidateFilters：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void endpointsAreDenyByDefaultAndValidateFilters() throws Exception {
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mvc.perform(get("/api/v1/admin/cs/faqs")).andExpect(status().isUnauthorized());
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mvc.perform(get("/api/v1/admin/cs/faqs").with(jwt()))
                // 断言 HTTP 状态为 403 权限不足。
                .andExpect(status().isForbidden());
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mvc.perform(get("/api/v1/admin/cs/faqs").param("status", "ACTIVE")
                        // 为模拟 HTTP 请求附加当前场景的认证或请求处理器。
                        .with(actor(REVIEWER_ID)))
                // 断言 HTTP 状态为 400 参数错误。
                .andExpect(status().isBadRequest());
    }

    // 准备FAQ 问答与审核流程测试所需身份、数据或模拟依赖，使场景具备确定前置条件。
    private org.springframework.test.web.servlet.request.RequestPostProcessor actor(long userId) {
        // 取得TestAccessTokens经 bearerWithoutRoleClaims 处理得到的业务值，保存为bearer供后续使用。
        String bearer = com.example.smartmall.test.TestAccessTokens.bearerWithoutRoleClaims(tokenContext, userId);
        // 返回按当前业务参数计算或拼接得到的值。
        return request -> { request.addHeader("Authorization", bearer); return request; };
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 connectionLostBeforeApprovalAuditRollsBackKnowledgeAndAllowsVersionedRetry：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void connectionLostBeforeApprovalAuditRollsBackKnowledgeAndAllowsVersionedRetry() throws Exception {
        // 取得按当前业务参数计算或拼接得到的值，保存为created供后续使用。
        String created = mvc.perform(post("/api/v1/admin/cs/faqs").with(actor(AUTHOR_ID))
                        // 查询当前业务数据；动态值通过参数绑定传入。
                        .contentType(MediaType.APPLICATION_JSON).content("""
                        {"productId":"%d","title":"Synthetic rollback FAQ","question":"Synthetic question?","answer":"Synthetic answer."}
                        """.formatted(PRODUCT_ID)))
                // 断言 HTTP 状态为 201 创建成功。
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        // 取得JSON 文本解析出的树节点，保存为data供后续使用。
        var data = json.readTree(created).path("data");
        // 取得data经 path 处理得到的业务值，保存为FAQ 主记录供后续使用。
        String faq = data.path("faq").path("id").asText();
        // 取得data经 path 处理得到的业务值，保存为版本号供后续使用。
        String version = data.path("versions").get(0).path("id").asText();
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mvc.perform(post("/api/v1/admin/cs/faqs/{id}/versions/{version}/submit", faq, version)
                        // 为模拟 HTTP 请求附加当前场景的认证或请求处理器。
                        .with(actor(AUTHOR_ID)).contentType(MediaType.APPLICATION_JSON).content("{\"expectedFaqVersion\":0}"))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk());
        // 取得AtomicBoolean对象，保存为armed供后续使用。
        var armed = new java.util.concurrent.atomic.AtomicBoolean(true);
        // 向上方调用传入按当前业务参数计算或拼接得到的值。
        org.mockito.Mockito.doAnswer(call -> {
            // 若armed经 compareAndSet 处理得到的业务值，进入此分支处理。
            if (armed.compareAndSet(true, false)) {
                // 断言实际值等于预期 2，核对当前场景的业务结果。
                assertThat(jdbc.queryForObject("SELECT version FROM ai_faq WHERE id = ?", Integer.class, faq)).isEqualTo(2);
                // 断言实际值等于预期 1，核对当前场景的业务结果。
                assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE requested_by = ?", Integer.class, REVIEWER_ID)).isEqualTo(1);
                // 断言当前业务条件成立。
                assertThat(jdbc.queryForObject("SELECT knowledge_version_id IS NOT NULL FROM ai_faq_version WHERE id = ?", Boolean.class, version)).isTrue();
                // 在回调中断开当前测试事务连接，验证最终授权复核失败时整笔写入回滚。
                com.example.smartmall.test.MySqlTransactionDisconnect.killCurrentTransaction(jdbc, faultDataSource);
            }
            // 返回call中的callRealMethod。
            return call.callRealMethod();
        // 传入目标 Java 类型，供数据库列转换、反射检查或模拟依赖匹配使用。
        }).when(jdbc).update(org.mockito.ArgumentMatchers.contains("INSERT INTO sys_audit_log"), org.mockito.ArgumentMatchers.any(Object[].class));
        // 取得按当前业务参数计算或拼接得到的值，保存为HTTP 响应供后续使用。
        var response = mvc.perform(post("/api/v1/admin/cs/faqs/{id}/versions/{version}/approve", faq, version)
                        // 为模拟 HTTP 请求附加当前场景的认证或请求处理器。
                        .with(actor(REVIEWER_ID)).contentType(MediaType.APPLICATION_JSON).content("{\"expectedFaqVersion\":1}"))
                // 断言 HTTP 状态为 503 依赖不可用。
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("ERR-009"))
                // 核对响应头或响应内容符合本场景的公开协议。
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Retry-After", "1"))
                // 取得模拟请求响应，供后续提取资源 ID、令牌或检查响应内容。
                .andReturn().getResponse().getContentAsString();
        // 断言当前业务条件不成立。
        assertThat(armed).isFalse();
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(response).doesNotContain("jdbc:mysql", "smart_mall_test", "Synthetic question", "Synthetic answer");
        // 断言实际值等于预期 1，核对当前场景的业务结果。
        assertThat(jdbc.queryForObject("SELECT version FROM ai_faq WHERE id = ?", Integer.class, faq)).isEqualTo(1);
        // 断言当前业务条件成立。
        assertThat(jdbc.queryForObject("SELECT approved_by IS NULL AND knowledge_version_id IS NULL AND status = 'PENDING_REVIEW' FROM ai_faq_version WHERE id = ?", Boolean.class, version)).isTrue();
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_source WHERE created_by = ?", Integer.class, REVIEWER_ID)).isZero();
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE requested_by = ?", Integer.class, REVIEWER_ID)).isZero();
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code = 'FAQ_REVIEW_APPROVED' AND actor_user_id = ?", Integer.class, REVIEWER_ID)).isZero();
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mvc.perform(post("/api/v1/admin/cs/faqs/{id}/versions/{version}/approve", faq, version)
                        // 为模拟 HTTP 请求附加当前场景的认证或请求处理器。
                        .with(actor(REVIEWER_ID)).contentType(MediaType.APPLICATION_JSON).content("{\"expectedFaqVersion\":1}"))
                // 断言 HTTP 状态为 202 已受理。
                .andExpect(status().isAccepted());
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mvc.perform(post("/api/v1/admin/cs/faqs/{id}/versions/{version}/approve", faq, version)
                        // 为模拟 HTTP 请求附加当前场景的认证或请求处理器。
                        .with(actor(REVIEWER_ID)).contentType(MediaType.APPLICATION_JSON).content("{\"expectedFaqVersion\":1}"))
                // 断言 HTTP 状态为 409 状态冲突。
                .andExpect(status().isConflict());
        // 断言实际值等于预期 1，核对当前场景的业务结果。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_source WHERE created_by = ?", Integer.class, REVIEWER_ID)).isEqualTo(1);
        // 断言实际值等于预期 1，核对当前场景的业务结果。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE requested_by = ?", Integer.class, REVIEWER_ID)).isEqualTo(1);
        // 断言实际值等于预期 1，核对当前场景的业务结果。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code = 'FAQ_REVIEW_APPROVED' AND actor_user_id = ?", Integer.class, REVIEWER_ID)).isEqualTo(1);
    }
}
