// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 Spring 认证与权限支持。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 引入 Spring 模拟 Servlet 请求验证支持。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 引入 Spring 模拟 Servlet 请求验证支持。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
// 引入 Spring 模拟 Servlet 请求验证支持。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 Spring 模拟 Servlet 请求验证支持。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入专用合成 JWT 密钥，供集成测试签发和验证令牌。
import com.example.smartmall.test.JwtTestKeys;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.Path;
// 引入 Java 独立数据库连接和 SQL 故障控制工具。
import java.sql.DriverManager;
// 引入数据库迁移工具，使用项目真实表结构和约束。
import org.flywaydb.core.Flyway;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.BeforeEach;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.Test;
// 引入 Spring 测试依赖注入支持。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 Spring 模拟 Servlet 请求验证支持。
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
// 引入 Spring 应用上下文及 HTTP 测试支持。
import org.springframework.boot.test.context.SpringBootTest;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.core.io.FileSystemResource;
// 引入 Spring 数据库 SQL 操作支持。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.jdbc.datasource.init.ScriptUtils;
// 引入 Spring 认证与权限支持。
import org.springframework.security.core.authority.SimpleGrantedAuthority;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertySource;
// 引入 Spring 模拟 Servlet 请求验证支持。
import org.springframework.test.web.servlet.MockMvc;
// 引入 Spring 测试上下文生命周期隔离支持。
import org.springframework.test.annotation.DirtiesContext;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.MySQLContainer;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.utility.DockerImageName;

// 验证商品索引任务 HTTP 接口的授权边界及响应契约。
/** HTTP authorization and response contract for B05 product index jobs. */
// 启动实际 Spring Boot 测试上下文；随机端口模式通过真实 HTTP 覆盖过滤器与控制器。
@SpringBootTest(properties={
        // 关闭测试启动横幅；限制测试日志级别。
        "spring.main.banner-mode=off","logging.level.root=WARN",
        // 关闭审计导出任务；关闭RAG 恢复任务。
        "smart-mall.admin.audit-export.enabled=false","smart-mall.rag.recovery.enabled=false",
        // 关闭商品增量工作线程；关闭商品索引重建。
        "smart-mall.search.product-worker.enabled=false","smart-mall.search.product-rebuild.enabled=false",
        // 关闭商品索引清理；关闭知识索引工作线程。
        "smart-mall.search.product-cleanup.enabled=false","smart-mall.knowledge.index-worker.enabled=false",
        // 关闭订单超时任务；关闭对象存储集成。
        "smart-mall.trade.order-timeout.enabled=false","smart-mall.infrastructure.minio.enabled=false",
        // 为测试对象存储提供合成认证值。
        "smart-mall.infrastructure.minio.access-key=synthetic","smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        // 指定本地测试上游或空地址；配置合成上游标识或空值。
        "smart-mall.embedding.base-url=","smart-mall.embedding.api-key=","smart-mall.chat.base-url=","smart-mall.chat.api-key=",
        // 设置测试 Elasticsearch 地址。
        "spring.elasticsearch.uris=http://127.0.0.1:1"})
// 在本类结束后废弃 Spring 上下文，隔离监视桩和连接池状态。
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
// 启用 MockMvc，通过 Spring Servlet 过滤器与控制器链验证接口。
@AutoConfigureMockMvc
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 验证商品索引任务查询和重试的集成行为。
class ProductIndexJobIT {

    // 保存 EVENT_ID 业务标识，供本类场景共享。
    private static final long EVENT_ID = 88981001L;
    // 保存 JOB_ID 业务标识，供本类场景共享。
    private static final long JOB_ID = 88981002L;
    // 保存 PRODUCT_ID 业务标识，供本类场景共享。
    private static final long PRODUCT_ID = 88010001L;
    // 保存 ACTOR_ID 业务标识，供本类场景共享。
    private static final long ACTOR_ID = 88981010L;
    // 保存 合成的个人信息加密密钥、MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY，供本类场景共享。
    private static final String ENCRYPTION_KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    // 保存 合成的个人信息摘要密钥、YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY，供本类场景共享。
    private static final String HMAC_KEY = "YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    // 让 Testcontainers 管理下面的测试依赖。
    @Container
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 固定 MySQL 测试镜像版本，保持数据库约束行为可重复。
            DockerImageName.parse("mysql:8.0.36"))
            // 隔离测试数据库名称。
            .withDatabaseName("smart_mall_product_job_api_it")
            // 设置合成数据库用户名。
            .withUsername("smart_mall_test")
            // 设置合成测试口令。
            .withPassword("smart_mall_test_password")
            // 设置容器启动参数。
            .withCommand("--log-bin-trust-function-creators=1");

    // 将下面的方法作为容器连接参数的动态配置来源。
    @DynamicPropertySource
    // 将容器连接参数与测试配置传入应用上下文。
    // 参数 registry：动态配置注册器。
    static void registerProperties(DynamicPropertyRegistry registry) {
        // 使用测试 MySQL 容器的 JDBC 地址。
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        // 使用测试数据库用户名。
        registry.add("spring.datasource.username", MYSQL::getUsername);
        // 使用容器合成数据库口令。
        registry.add("spring.datasource.password", MYSQL::getPassword);
        // 使用 Redis 容器实际宿主地址。
        registry.add("spring.data.redis.host", () -> "127.0.0.1");
        // 使用 Redis 映射到宿主机的端口。
        registry.add("spring.data.redis.port", () -> 1);
        // 配置合成的个人信息加密密钥。
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        // 配置合成的个人信息摘要密钥。
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        // 使用测试专用 JWT 私钥进行签名。
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 使用测试专用 JWT 公钥验证令牌。
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        // 按夹具设置management.health.redis.enabled。
        registry.add("management.health.redis.enabled", () -> false);
        // 按夹具设置ES 健康检查。
        registry.add("management.health.elasticsearch.enabled", () -> false);
        // 按夹具设置Redis 仓储扫描。
        registry.add("spring.data.redis.repositories.enabled", () -> false);
        // 按夹具设置springdoc.api-docs.enabled。
        registry.add("springdoc.api-docs.enabled", () -> false);
    }

    // 从测试上下文注入实际业务依赖。
    @Autowired
    // 保存 经过 Spring Servlet 链的测试客户端，供后续测试步骤使用。
    private MockMvc mockMvc;

    // 从测试上下文注入实际业务依赖。
    @Autowired
    // 保存 直接核对数据库事实的 JDBC 模板，供后续测试步骤使用。
    private JdbcTemplate jdbc;
    // 从测试上下文注入测试应用上下文。
    @Autowired private org.springframework.context.ApplicationContext context;

    // 在每个用例前准备隔离状态。
    @BeforeEach
    // 准备任务 HTTP 测试需要的数据库夹具。
    void seedFixture() throws Exception {
        // 断言 context.getBeansOfType(com.example.smartmall.admin.application.AuditExportWorkerService.class)为空集合或空值。
        org.assertj.core.api.Assertions.assertThat(context.getBeansOfType(com.example.smartmall.admin.application.AuditExportWorkerService.class)).isEmpty();
        // 当 jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history", Integer.class) == 0 成立时进入该场景分支。
        if (jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history", Integer.class) == 0) {
            // 按项目真实迁移路径配置测试表结构，并禁用占位替换以保留 SQL 内容。
            Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                    // 按项目真实迁移路径配置测试表结构，并禁用占位替换以保留 SQL 内容。
                    .locations("classpath:db/migration").placeholderReplacement(false)
                    // 在测试数据库连接上执行指定项目合成 SQL 文件。
                    .cleanDisabled(true).load().migrate();
        }
        // 按 (jdbc.queryForObject("SELECT COUNT(*) 条件决定是否处理当前请求或退出等待。
        if (jdbc.queryForObject("SELECT COUNT(*) FROM mall_product WHERE id = ?", Integer.class,
                // 绑定本次调用的参数：PRODUCT_ID) == 0；所属方、记录范围和预期值由当前场景明确给定。
                PRODUCT_ID) == 0) {
            // 在独立数据库连接范围内执行操作，结束时自动释放连接。
            try (var connection = DriverManager.getConnection(
                    // 使用测试容器提供的 JDBC 地址及合成用户名、口令建立隔离数据库连接。
                    MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
                // 加载项目已有合成目录种子 SQL。
                ScriptUtils.executeSqlScript(connection,
                        // 确定当前场景的验收证据或合成资源文件路径。
                        new FileSystemResource(Path.of("../deploy/seed/catalog-demo.sql")));
            }
        }
        // 移除索引任务中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM ops_index_job WHERE id = ?", JOB_ID);
        // 移除Outbox 事件中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM ops_outbox_event WHERE id = ?", EVENT_ID);
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT IGNORE INTO sys_user(id,username,password_hash,nickname,status) VALUES (?, 'product_job_manager_fixture','synthetic-unused','Synthetic manager','ACTIVE')",ACTOR_ID);
        // 向用户角色关联授予 PRODUCT_OPERATOR，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",ACTOR_ID);
        // 向Outbox 事件写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ops_outbox_event
                  (id, event_id, aggregate_type, aggregate_id, aggregate_version, event_type,
                   payload_json, status, retry_count)
                VALUES (?, '01K80000000000000000000002', 'PRODUCT', ?, 100,
                        'PRODUCT_UPSERT', JSON_OBJECT(), 'DEAD', 1)
                """, EVENT_ID, PRODUCT_ID);
        // 向索引任务写入FAILED状态的合成前置记录，固定后续接口与事务断言的起点。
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

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证索引任务列表和重试入口分别执行认证与权限检查。
    void protectsListAndRetryWithAuthenticationAndPermission() throws Exception {
        // 场景 /api/v1/admin/catalog/index-jobs：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/admin/catalog/index-jobs"))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isUnauthorized());
        // 场景 /api/v1/admin/catalog/index-jobs：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/admin/catalog/index-jobs").with(jwt()))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isForbidden());
        // 场景 /api/v1/admin/catalog/index-jobs：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/admin/catalog/index-jobs")
                        // 设置查询参数 productId=Long.toString(PRODUCT_ID，覆盖筛选、排序与分页条件。
                        .param("productId", Long.toString(PRODUCT_ID))
                        .with(manager()))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.code 的值为 "0"。
                .andExpect(jsonPath("$.code").value("0"))
                // 核对响应 JSON 字段 $.data.total 的值为 1。
                .andExpect(jsonPath("$.data.total").value(1))
                // 核对响应 JSON 字段 $.data.items[0].jobType 的值为 "PRODUCT_UPSERT"。
                .andExpect(jsonPath("$.data.items[0].jobType").value("PRODUCT_UPSERT"))
                // 核对响应 JSON 字段 $.data.items[0].errorCode 的值为 "INDEX_UNAVAILABLE"。
                .andExpect(jsonPath("$.data.items[0].errorCode").value("INDEX_UNAVAILABLE"))
                // 选择响应 JSON 字段 $.data.items[0].errorMessage，继续核对其值或是否可见。
                .andExpect(jsonPath("$.data.items[0].errorMessage")
                        // 将上一行选定的 JSON 字段与本行期望值比较。
                        .value("Search index service is currently unavailable."));
        // 场景 /api/v1/admin/catalog/index-jobs/：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/admin/catalog/index-jobs/" + JOB_ID)
                        .with(manager()))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.id 的值为 Long.toString(JOB_ID。
                .andExpect(jsonPath("$.data.id").value(Long.toString(JOB_ID)))
                // 核对响应 JSON 字段 $.data.targetVersion 的值为 "100"。
                .andExpect(jsonPath("$.data.targetVersion").value("100"));
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证可重试任务返回 202，响应不泄露内部敏感详情。
    void acceptsEligibleRetryAndReturns202WithoutSensitiveDetails() throws Exception {
        // 场景 /api/v1/admin/catalog/index-jobs/：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/admin/catalog/index-jobs/" + JOB_ID + "/retry")
                        .with(manager()))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isAccepted())
                // 核对响应 JSON 字段 $.code 的值为 "0"。
                .andExpect(jsonPath("$.code").value("0"))
                // 核对响应 JSON 字段 $.data.jobId 的值为 Long.toString(JOB_ID。
                .andExpect(jsonPath("$.data.jobId").value(Long.toString(JOB_ID)))
                // 核对响应 JSON 字段 $.data.status 的值为 "RETRY_WAIT"。
                .andExpect(jsonPath("$.data.status").value("RETRY_WAIT"))
                // 选择响应 JSON 字段 $.data.nextRetryAt，继续核对其值或是否可见。
                .andExpect(jsonPath("$.data.nextRetryAt").exists())
                // 要求响应不暴露 $.data.apiKey 字段。
                .andExpect(jsonPath("$.data.apiKey").doesNotExist())
                // 要求响应不暴露 $.data.stackTrace 字段。
                .andExpect(jsonPath("$.data.stackTrace").doesNotExist());
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证非法筛选条件和已耗尽的重试预算被拒绝。
    void rejectsInvalidFilterAndExhaustedRetryBudget() throws Exception {
        // 场景 /api/v1/admin/catalog/index-jobs：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/admin/catalog/index-jobs")
                        // 设置查询参数 status="INDEXING"，覆盖筛选、排序与分页条件。
                        .param("status", "INDEXING").with(manager()))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isBadRequest())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-001"。
                .andExpect(jsonPath("$.code").value("ERR-001"));
        // 更新索引任务的 retry_count = max_retry，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ops_index_job SET retry_count = max_retry WHERE id = ?", JOB_ID);
        // 场景 /api/v1/admin/catalog/index-jobs/：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/admin/catalog/index-jobs/" + JOB_ID + "/retry")
                        .with(manager()))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isConflict())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));
    }

    // 构造拥有索引任务管理权限的测试认证，用于 MockMvc 权限边界。
    private org.springframework.test.web.servlet.request.RequestPostProcessor manager() {
        // 构造明确的测试权限，验证接口是否要求对应操作授权，并返回该测试对象。
        return jwt().jwt(j->j.subject(Long.toString(ACTOR_ID))).authorities(new SimpleGrantedAuthority("index-job:manage"));
    }
}
