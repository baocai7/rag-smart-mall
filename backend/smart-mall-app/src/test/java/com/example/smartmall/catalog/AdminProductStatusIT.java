// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入 AssertJ assertThat 断言入口，核对结果或异常。
import static org.assertj.core.api.Assertions.assertThat;
// 引入测试请求身份或安全处理器 jwt。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 引入 GET 请求构造器，通过测试上下文调用 HTTP 接口。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 引入 PATCH 请求构造器，通过测试上下文调用 HTTP 接口。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
// 引入 JSON 路径断言工具。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 HTTP 状态断言工具。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入固定测试 JWT 签名材料提供器。
import com.example.smartmall.test.JwtTestKeys;
// 引入明确 UTF-8 字节编码的常量。
import java.nio.charset.StandardCharsets;
// 引入编码固定测试配置值的工具。
import java.util.Base64;
// 引入 Hamcrest 匹配器 Matchers，辅助检查响应内容和集合。
import org.hamcrest.Matchers;
// 引入标记逐测试初始化方法的注解。
import org.junit.jupiter.api.BeforeEach;
// 引入标记测试方法的注解。
import org.junit.jupiter.api.Test;
// 引入从测试上下文注入依赖的注解。
import org.springframework.beans.factory.annotation.Autowired;
// 引入自动配置 HTTP 测试客户端的注解。
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
// 引入加载 Spring Boot 测试上下文的注解。
import org.springframework.boot.test.context.SpringBootTest;
// 引入读写隔离测试数据库的工具。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 SimpleGrantedAuthority，支持本组测试的输入构造或结果核对。
import org.springframework.security.core.authority.SimpleGrantedAuthority;
// 引入注册容器连接与测试配置的工具。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入标记动态测试配置方法的注解。
import org.springframework.test.context.DynamicPropertySource;
// 引入无需真实端口即可调用控制器的测试客户端。
import org.springframework.test.web.servlet.MockMvc;
// 引入隔离 MySQL 测试容器。
import org.testcontainers.containers.MySQLContainer;
// 引入声明受 Testcontainers 管理容器的注解。
import org.testcontainers.junit.jupiter.Container;
// 引入启用隔离容器生命周期的注解。
import org.testcontainers.junit.jupiter.Testcontainers;
// 引入指定容器镜像的类型。
import org.testcontainers.utility.DockerImageName;

// 加载实际 Spring Boot 应用上下文，验证控制器到数据库的完整调用。
@SpringBootTest
// 注入 MockMvc，在测试进程内执行 HTTP 请求与响应断言。
@AutoConfigureMockMvc
// 由 Testcontainers 管理本类测试容器的启动和释放。
@Testcontainers
// 验证后台商品状态流转接口的业务行为、错误边界及返回数据。
class AdminProductStatusIT {

    // 保存CATEGORY_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long CATEGORY_ID = 9_830_001L;
    // 保存OPERATOR_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long OPERATOR_ID = 9_830_002L;
    // 保存PRODUCT_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long PRODUCT_ID = 9_830_003L;
    // 保存SKU_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long SKU_ID = 9_830_004L;
    // 保存FILE_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long FILE_ID = 9_830_005L;
    // 保存MEDIA_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long MEDIA_ID = 9_830_006L;
    // 保存固定测试用个人信息加密配置，供本组用例复用。
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    // 保存固定测试用个人信息 HMAC 配置，供本组用例复用。
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    // 声明由测试框架管理的隔离容器实例。
    @Container
    // 创建本组独享的 MySQL 容器定义，避免访问开发数据库。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 固定测试容器镜像版本，保持数据库或缓存行为可重复。
            DockerImageName.parse("mysql:8.0.36"))
            // 为本组隔离测试指定独立数据库名称。
            .withDatabaseName("smart_mall_admin_product_status_it")
            // 设置隔离测试数据库账号。
            .withUsername("smart_mall_test")
            // 设置隔离容器专用的固定测试密码。
            .withPassword("smart_mall_test_password")
            // 允许测试数据库创建所需函数或触发器，供故障和迁移场景使用。
            .withCommand("--log-bin-trust-function-creators=1");

    // 注册在容器启动后取得的动态连接配置。
    @DynamicPropertySource
    // 将隔离测试容器的连接信息和本用例所需配置注入 Spring 测试上下文。
    static void registerProperties(DynamicPropertyRegistry registry) {
        // 将隔离 MySQL 容器的JDBC 地址提供给测试数据源。
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        // 将隔离 MySQL 容器的测试用户名提供给测试数据源。
        registry.add("spring.datasource.username", MYSQL::getUsername);
        // 将隔离 MySQL 容器的测试密码提供给测试数据源。
        registry.add("spring.datasource.password", MYSQL::getPassword);
        // 配置测试 Redis 主机地址。
        registry.add("spring.data.redis.host", () -> "127.0.0.1");
        // 配置测试 Redis 端口，本组不依赖 Redis 服务。
        registry.add("spring.data.redis.port", () -> 1);
        // 注入固定测试用的 个人信息加密配置值，供测试上下文初始化。
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        // 注入固定测试用的 个人信息 HMAC 配置值，供测试上下文初始化。
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        // 注入固定测试用的 JWT 签名私钥，供测试上下文初始化。
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 注入固定测试用的 JWT 验签公钥，供测试上下文初始化。
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        // 注册测试前端源地址，满足安全配置初始化要求。
        registry.add("smart-mall.security.cors.allowed-origins[0]", () -> "http://localhost:5173");
        // 关闭本组未使用的 Redis 健康探测。
        registry.add("management.health.redis.enabled", () -> "false");
        // 关闭本组未使用的 Elasticsearch 健康探测。
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        // 关闭 Redis 仓储自动扫描，避免引入本组无关依赖。
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        // 关闭测试上下文的接口文档生成，缩小初始化范围。
        registry.add("springdoc.api-docs.enabled", () -> "false");
    }

    // 从 Spring 测试上下文注入真实测试依赖。
    @Autowired
    // 保存Spring HTTP 测试客户端，供本组用例复用。
    private MockMvc mockMvc;

    // 从 Spring 测试上下文注入真实测试依赖。
    @Autowired
    // 保存隔离数据库 JDBC 访问入口，供本组用例复用。
    private JdbcTemplate jdbcTemplate;

    // 每个测试用例执行前调用初始化方法。
    @BeforeEach
    // 在每个测试前重建本组测试数据，避免其他用例的写入影响断言；此方法只由测试生命周期调用。
    void resetState() {
        // 移除本组测试上次可能遗留的故障触发器，使其他状态变更用例不受影响。
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS test_fail_product_status_outbox");
        // 仅按本组测试条件清除商品审计日志夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_audit_log WHERE target_type = 'MALL_PRODUCT' AND target_id = ?",
                // 将测试 ID 转为响应或 SQL 参数使用的十进制字符串。
                Long.toUnsignedString(PRODUCT_ID));
        // 仅按本组测试条件清除商品 Outbox 事件夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM ops_outbox_event WHERE aggregate_type = 'PRODUCT' AND aggregate_id = ?",
                PRODUCT_ID);
        // 仅按本组测试条件清除商品媒体关联夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE product_id = ?", PRODUCT_ID);
        // 仅按本组测试条件清除SKU夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_sku WHERE product_id = ?", PRODUCT_ID);
        // 仅按本组测试条件清除商品夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        // 仅按本组测试条件清除文件对象夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id = ?", FILE_ID);
        // 仅按本组测试条件清除分类夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        // 仅按本组测试条件清除用户角色关联夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        // 仅按本组测试条件清除用户夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);

        // 向隔离测试数据库写入用户夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'product_status_operator', '$2a$12$test-only-unused-hash',
                        'Product status operator', 'ACTIVE')
                """, OPERATOR_ID);
        // 向隔离测试数据库写入用户角色关联夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO sys_user_role(user_id, role_id)
                SELECT ?, id FROM sys_role WHERE role_code = 'PRODUCT_OPERATOR'
                """, OPERATOR_ID);
        // 向隔离测试数据库写入分类夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, sort_order, status)
                VALUES (?, NULL, 'STATUS_CATEGORY', 'Status category', 1, '/', 1, 'ENABLED')
                """, CATEGORY_ID);
        // 向隔离测试数据库写入商品夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, version, created_by, updated_by)
                VALUES (?, 'STATUS_PRODUCT', ?, 'Status product', 'DRAFT', 0, ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, OPERATOR_ID, OPERATOR_ID);
        // 向隔离测试数据库写入SKU夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status, version)
                VALUES (?, ?, 'STATUS_SKU', JSON_OBJECT(), UNHEX(SHA2('status-sku', 256)),
                        99.00, 'ENABLED', 0)
                """, SKU_ID, PRODUCT_ID);
        // 向隔离测试数据库写入文件对象夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES (?, 'status-it', 'product-media/status/main.png', 'main.png',
                        'image/png', 8, UNHEX(SHA2('status-image', 256)),
                        'PRODUCT_MEDIA', 'ACTIVE', ?)
                """, FILE_ID, OPERATOR_ID);
        // 向隔离测试数据库写入商品媒体关联夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order, alt_text)
                VALUES (?, ?, ?, 'IMAGE', 1, 0, 'Main image')
                """, MEDIA_ID, PRODUCT_ID, FILE_ID);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证状态变更要求已认证身份及目录管理权限。
    void statusChangeRequiresAuthenticationAndCatalogPermission() throws Exception {
        // 通过 MockMvc 执行商品状态变更请求，随后核对接口响应。
        mockMvc.perform(statusChange("PENDING_REVIEW", 0))
                // 断言 HTTP 响应为 401，身份未认证。
                .andExpect(status().isUnauthorized());

        // 通过 MockMvc 执行商品状态变更请求，随后核对接口响应。
        mockMvc.perform(statusChange("PENDING_REVIEW", 0)
                        // 为该请求附加指定的测试身份及权限。
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read"))))
                // 断言 HTTP 响应为 403，当前身份没有访问权限。
                .andExpect(status().isForbidden())
                // 核对统一响应码为 "ERR-003"。
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证商品从待审到上架再下架的完整流程，同步核对版本、Outbox、审计及公开可见性。
    void fullLifecycleWritesVersionedOutboxAndAuditAndControlsPublicVisibility() throws Exception {
        // 通过 MockMvc 执行商品状态变更请求，随后核对接口响应。
        mockMvc.perform(statusChange("PENDING_REVIEW", 0).with(manager()))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对product.status（状态）为 "PENDING_REVIEW"。
                .andExpect(jsonPath("$.data.product.status").value("PENDING_REVIEW"))
                // 核对product.mysqlVersion（MySQL 数据版本）为 1。
                .andExpect(jsonPath("$.data.product.mysqlVersion").value(1))
                // 核对Outbox 事件 ID为 。
                .andExpect(jsonPath("$.data.outboxEventId").value(
                        Matchers.matchesPattern("[0-9A-HJKMNP-TV-Z]{26}")));

        // 通过 MockMvc 执行商品状态变更请求，随后核对接口响应。
        mockMvc.perform(statusChange("ON_SALE", 1).with(manager()))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对product.status（状态）为 "ON_SALE"。
                .andExpect(jsonPath("$.data.product.status").value("ON_SALE"))
                // 核对product.mysqlVersion（MySQL 数据版本）为 2。
                .andExpect(jsonPath("$.data.product.mysqlVersion").value(2))
                // 确认product.publishedAt（发布时间）已经填充有效内容。
                .andExpect(jsonPath("$.data.product.publishedAt").isNotEmpty());

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/products/" + PRODUCT_ID))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对ID为 Long.toString(PRODUCT_ID。
                .andExpect(jsonPath("$.data.id").value(Long.toString(PRODUCT_ID)));

        // 通过 MockMvc 执行商品状态变更请求，随后核对接口响应。
        mockMvc.perform(statusChange("OFF_SALE", 2).with(manager()))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对product.status（状态）为 "OFF_SALE"。
                .andExpect(jsonPath("$.data.product.status").value("OFF_SALE"))
                // 核对product.mysqlVersion（MySQL 数据版本）为 3。
                .andExpect(jsonPath("$.data.product.mysqlVersion").value(3));

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/products/" + PRODUCT_ID))
                // 断言 HTTP 响应为 404，资源不存在或不可见。
                .andExpect(status().isNotFound());

        // 从隔离数据库查询商品 Outbox 事件事实，核对请求后的持久化结果。
        assertThat(jdbcTemplate.queryForList("""
                SELECT aggregate_version, event_type, status,
                       JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.status')) AS product_status
                FROM ops_outbox_event
                WHERE aggregate_type = 'PRODUCT' AND aggregate_id = ?
                ORDER BY aggregate_version
                """, PRODUCT_ID))
                // 提取结果中的指定业务字段，继续核对内容及顺序。
                .extracting(
                        row -> ((Number) row.get("aggregate_version")).longValue(),
                        row -> row.get("event_type"),
                        row -> row.get("status"),
                        row -> row.get("product_status"))
                // 核对结果与预期数据完全一致，并保留预期顺序。
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(1L, "PRODUCT_DELETE", "NEW", "PENDING_REVIEW"),
                        org.assertj.core.groups.Tuple.tuple(2L, "PRODUCT_UPSERT", "NEW", "ON_SALE"),
                        org.assertj.core.groups.Tuple.tuple(3L, "PRODUCT_DELETE", "NEW", "OFF_SALE"));

        // 从隔离数据库查询商品审计日志事实，核对请求后的持久化结果。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_audit_log
                WHERE target_type = 'MALL_PRODUCT' AND target_id = ?
                  AND action_code = 'PRODUCT_STATUS_CHANGED'
                  AND actor_role_code = 'PRODUCT_OPERATOR'
                """, Integer.class, Long.toUnsignedString(PRODUCT_ID))).isEqualTo(3);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证非法状态迁移和过期版本不会额外追加 Outbox 或审计记录。
    void invalidTransitionAndStaleVersionDoNotCreateExtraEvents() throws Exception {
        // 通过 MockMvc 执行商品状态变更请求，随后核对接口响应。
        mockMvc.perform(statusChange("ON_SALE", 0).with(manager()))
                // 断言 HTTP 响应为 422，业务约束不允许本次操作。
                .andExpect(status().isUnprocessableEntity())
                // 核对统一响应码为 "ERR-007"。
                .andExpect(jsonPath("$.code").value("ERR-007"));

        // 通过 MockMvc 执行商品状态变更请求，随后核对接口响应。
        mockMvc.perform(statusChange("PENDING_REVIEW", 0).with(manager()))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk());

        // 通过 MockMvc 执行商品状态变更请求，随后核对接口响应。
        mockMvc.perform(statusChange("ON_SALE", 0).with(manager()))
                // 断言 HTTP 响应为 409，版本或唯一性冲突。
                .andExpect(status().isConflict())
                // 核对统一响应码为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 断言该商品的 Outbox 事件数量等于预期值。
        assertThat(outboxCount()).isEqualTo(1);
        // 断言该商品的审计记录数量等于预期值。
        assertThat(auditCount()).isEqualTo(1);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证发布商品要求启用分类、可用主图及启用 SKU，缺项时保持待审状态和版本。
    void publicationRequiresEnabledCategoryActiveMainImageAndEnabledSku() throws Exception {
        // 通过 MockMvc 执行商品状态变更请求，随后核对接口响应。
        mockMvc.perform(statusChange("PENDING_REVIEW", 0).with(manager()))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk());
        // 将测试分类的启用或业务状态设为 'DISABLED'，构造对应筛选或写入前提。
        jdbcTemplate.update("UPDATE mall_category SET status = 'DISABLED' WHERE id = ?", CATEGORY_ID);
        // 将测试文件对象的启用或业务状态设为 'FAILED'，构造对应筛选或写入前提。
        jdbcTemplate.update("UPDATE sys_file_object SET status = 'FAILED' WHERE id = ?", FILE_ID);
        // 将测试SKU的启用或业务状态设为 'DISABLED'，构造对应筛选或写入前提。
        jdbcTemplate.update("UPDATE mall_sku SET status = 'DISABLED' WHERE id = ?", SKU_ID);

        // 通过 MockMvc 执行商品状态变更请求，随后核对接口响应。
        mockMvc.perform(statusChange("ON_SALE", 1).with(manager()))
                // 断言 HTTP 响应为 422，业务约束不允许本次操作。
                .andExpect(status().isUnprocessableEntity())
                // 选择响应中的响应错误说明，核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath("$.message", Matchers.containsString("category must be enabled")))
                // 选择响应中的响应错误说明，核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath("$.message", Matchers.containsString("active main image")))
                // 选择响应中的响应错误说明，核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath("$.message", Matchers.containsString("enabled SKU")));

        // 断言商品数据库状态等于预期值。
        assertThat(productStatus()).isEqualTo("PENDING_REVIEW");
        // 断言商品数据库版本等于预期值。
        assertThat(productVersion()).isEqualTo(1);
        // 断言该商品的 Outbox 事件数量等于预期值。
        assertThat(outboxCount()).isEqualTo(1);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证下架商品重新发布必须先回到待审核状态。
    void offSaleProductMustReturnToReviewBeforeRepublish() throws Exception {
        // 以目录管理员身份变更商品状态并确认请求成功，用于搭建后续生命周期场景。
        changeSuccessfully("PENDING_REVIEW", 0);
        // 以目录管理员身份变更商品状态并确认请求成功，用于搭建后续生命周期场景。
        changeSuccessfully("ON_SALE", 1);
        // 以目录管理员身份变更商品状态并确认请求成功，用于搭建后续生命周期场景。
        changeSuccessfully("OFF_SALE", 2);

        // 通过 MockMvc 执行商品状态变更请求，随后核对接口响应。
        mockMvc.perform(statusChange("ON_SALE", 3).with(manager()))
                // 断言 HTTP 响应为 422，业务约束不允许本次操作。
                .andExpect(status().isUnprocessableEntity());
        // 通过 MockMvc 执行商品状态变更请求，随后核对接口响应。
        mockMvc.perform(statusChange("PENDING_REVIEW", 3).with(manager()))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对product.mysqlVersion（MySQL 数据版本）为 4。
                .andExpect(jsonPath("$.data.product.mysqlVersion").value(4));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 通过测试触发器制造 Outbox 写入失败，核对商品状态、版本及审计同步回滚。
    void outboxFailureRollsBackProductStatusAndAudit() throws Exception {
        // 执行测试 SQL，构造本用例的数据库状态。
        jdbcTemplate.execute("""
                CREATE TRIGGER test_fail_product_status_outbox
                BEFORE INSERT ON ops_outbox_event
                FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test outbox failure'
                """);
        // 在临时改变数据库事实后执行断言，并由 finally 恢复测试数据。
        try {
            // 通过 MockMvc 执行商品状态变更请求，随后核对接口响应。
            mockMvc.perform(statusChange("PENDING_REVIEW", 0).with(manager()))
                    // 断言 HTTP 响应为 503，依赖不可用。
                    .andExpect(status().isServiceUnavailable())
                    // 核对统一响应码为 "ERR-009"。
                    .andExpect(jsonPath("$.code").value("ERR-009"));
        // 无论断言是否成功都恢复本用例临时修改的商品事实。
        } finally {
            // 移除本组测试上次可能遗留的故障触发器，使其他状态变更用例不受影响。
            jdbcTemplate.execute("DROP TRIGGER IF EXISTS test_fail_product_status_outbox");
        }

        // 断言商品数据库状态等于预期值。
        assertThat(productStatus()).isEqualTo("DRAFT");
        // 断言商品数据库版本符合预期。
        assertThat(productVersion()).isZero();
        // 断言该商品的 Outbox 事件数量符合预期。
        assertThat(outboxCount()).isZero();
        // 断言该商品的审计记录数量符合预期。
        assertThat(auditCount()).isZero();
    }

    // 以目录管理员身份变更商品状态并确认请求成功，用于搭建后续生命周期场景。
    private void changeSuccessfully(String targetStatus, long version) throws Exception {
        // 通过 MockMvc 执行商品状态变更请求，随后核对接口响应。
        mockMvc.perform(statusChange(targetStatus, version).with(manager()))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder statusChange(
            // 保存targetStatus 测试夹具标识或固定输入，供本组用例复用。
            String targetStatus, long version) {
        // 返回前面构造的测试数据或数据库查询结果，供调用方断言。
        return patch("/api/v1/admin/products/" + PRODUCT_ID + "/status")
                // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                .contentType("application/json")
                // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                .content("""
                        {"status":"%s","version":%d}
                        """.formatted(targetStatus, version));
    }

    // 生成带操作人身份和 catalog:manage 权限的测试 JWT 请求处理器。
    private org.springframework.test.web.servlet.request.RequestPostProcessor manager() {
        // 返回可附加到请求上的测试 JWT 身份。
        return jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                // 为测试请求声明 catalog:manage 权限，使请求进入实际业务授权检查。
                .authorities(
                        // 构造 SimpleGrantedAuthority，作为本场景的确定输入或依赖。
                        new SimpleGrantedAuthority("catalog:manage"),
                        // 构造 SimpleGrantedAuthority，作为本场景的确定输入或依赖。
                        new SimpleGrantedAuthority("ROLE_PRODUCT_OPERATOR"));
    }

    // 直接读取测试商品当前数据库状态，核对 HTTP 请求后的持久化结果。
    private String productStatus() {
        // 执行测试 SQL，构造本用例的数据库状态。
        return jdbcTemplate.queryForObject(
                "SELECT status FROM mall_product WHERE id = ?", String.class, PRODUCT_ID);
    }

    // 读取测试商品当前版本号，验证成功写入或事务回滚后的版本变化。
    private int productVersion() {
        // 执行测试 SQL，构造本用例的数据库状态。
        return jdbcTemplate.queryForObject(
                "SELECT version FROM mall_product WHERE id = ?", Integer.class, PRODUCT_ID);
    }

    // 统计该商品产生的 Outbox 事件，核对事件与商品状态写入的原子性。
    private int outboxCount() {
        // 从隔离数据库查询商品 Outbox 事件事实，核对请求后的持久化结果。
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM ops_outbox_event
                WHERE aggregate_type = 'PRODUCT' AND aggregate_id = ?
                """, Integer.class, PRODUCT_ID);
    }

    // 统计该商品的审计记录，核对成功变更和回滚场景的审计数量。
    private int auditCount() {
        // 从隔离数据库查询商品审计日志事实，核对请求后的持久化结果。
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_audit_log
                WHERE target_type = 'MALL_PRODUCT' AND target_id = ?
                """, Integer.class, Long.toUnsignedString(PRODUCT_ID));
    }

    // 将固定测试字符串按 UTF-8 编码后转成 Base64，满足测试配置的密钥格式要求。
    private static String base64(String value) {
        // 返回固定输入的 UTF-8 Base64 编码，用于测试配置。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
