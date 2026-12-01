// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入测试请求身份或安全处理器 jwt。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 引入 DELETE 请求构造器，通过测试上下文调用 HTTP 接口。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
// 引入 POST 请求构造器，通过测试上下文调用 HTTP 接口。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
// 引入 PUT 请求构造器，通过测试上下文调用 HTTP 接口。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
// 引入 响应头断言工具。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
// 引入 JSON 路径断言工具。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 HTTP 状态断言工具。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入固定测试 JWT 签名材料提供器。
import com.example.smartmall.test.JwtTestKeys;
// 引入明确 UTF-8 字节编码的常量。
import java.nio.charset.StandardCharsets;
// 引入为固定规格生成 SHA-256 哈希的工具。
import java.security.MessageDigest;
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
// 验证后台 SKU 写入接口的业务行为、错误边界及返回数据。
class AdminProductSkuWriteIT {

    // 保存CATEGORY_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long CATEGORY_ID = 9_780_001L;
    // 保存COLOR_ATTRIBUTE_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long COLOR_ATTRIBUTE_ID = 9_780_002L;
    // 保存SIZE_ATTRIBUTE_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long SIZE_ATTRIBUTE_ID = 9_780_003L;
    // 保存OPERATOR_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long OPERATOR_ID = 9_780_004L;
    // 保存PRODUCT_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long PRODUCT_ID = 9_780_010L;
    // 保存EXISTING_SKU_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long EXISTING_SKU_ID = 9_780_020L;
    // 保存ORDER_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long ORDER_ID = 9_780_030L;
    // 保存ORDER_ITEM_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long ORDER_ITEM_ID = 9_780_031L;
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
            .withDatabaseName("smart_mall_admin_product_sku_write_it")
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
    void resetState() throws Exception {
        // 仅按本组测试条件清除订单项夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_order_item WHERE id = ?", ORDER_ITEM_ID);
        // 仅按本组测试条件清除订单夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_order WHERE id = ?", ORDER_ID);
        // 仅按本组测试条件清除SKU 规格关联夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_sku_spec WHERE sku_id = ?", EXISTING_SKU_ID);
        // 仅按本组测试条件清除SKU夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_sku WHERE product_id = ?", PRODUCT_ID);
        // 仅按本组测试条件清除商品夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        // 仅按本组测试条件清除分类属性模板夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_category_attribute WHERE category_id = ?", CATEGORY_ID);
        // 仅按本组测试条件清除属性夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_attribute WHERE id IN (?, ?)",
                COLOR_ATTRIBUTE_ID, SIZE_ATTRIBUTE_ID);
        // 仅按本组测试条件清除分类夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        // 仅按本组测试条件清除用户角色关联夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        // 仅按本组测试条件清除用户夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);

        // 向隔离测试数据库写入分类夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, category_code, name, level, path, status)
                VALUES (?, 'SKU_WRITE_CATEGORY', 'SKU write category', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        // 向隔离测试数据库写入属性夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_attribute
                  (id, attribute_code, name, value_type, option_json, status)
                VALUES (?, 'SKU_WRITE_COLOR', 'Color', 'OPTION',
                        JSON_ARRAY('Black', 'Silver'), 'ENABLED'),
                       (?, 'SKU_WRITE_SIZE', 'Size', 'TEXT', NULL, 'ENABLED')
                """, COLOR_ATTRIBUTE_ID, SIZE_ATTRIBUTE_ID);
        // 向隔离测试数据库写入分类属性模板夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_category_attribute
                  (category_id, attribute_id, required_flag, sku_flag, sort_order)
                VALUES (?, ?, 1, 1, 0), (?, ?, 1, 1, 1)
                """, CATEGORY_ID, COLOR_ATTRIBUTE_ID, CATEGORY_ID, SIZE_ATTRIBUTE_ID);
        // 向隔离测试数据库写入用户夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'sku_write_operator', '$2a$12$test-only-unused-hash',
                        'SKU writer', 'ACTIVE')
                """, OPERATOR_ID);
        // 向隔离测试数据库写入用户角色关联夹具，供当前场景读取或修改。
        jdbcTemplate.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",
                OPERATOR_ID);
        // 向隔离测试数据库写入商品夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, version,
                   created_by, updated_by)
                VALUES (?, 'SKU_WRITE_PRODUCT', ?, 'SKU write product', 'DRAFT', 3, ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, OPERATOR_ID, OPERATOR_ID);

        // 保存specJson 测试夹具标识或固定输入，供本组用例复用。
        String specJson = "{\"9780002\":\"Black\",\"9780003\":\"M\"}";
        // 向隔离测试数据库写入SKU夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, barcode, spec_json, spec_hash,
                   sale_price, market_price, weight_grams, status, sort_order, version)
                VALUES (?, ?, 'SKU_WRITE_EXISTING', 'BAR-EXISTING', ?, ?,
                        99.00, 129.00, 500, 'ENABLED', 0, 2)
                """, EXISTING_SKU_ID, PRODUCT_ID, specJson, sha256(specJson));
        // 向隔离测试数据库写入SKU 规格关联夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_sku_spec
                  (sku_id, attribute_id, option_code, value_text, sort_order)
                VALUES (?, ?, 'Black', 'Black', 0), (?, ?, NULL, 'M', 1)
                """, EXISTING_SKU_ID, COLOR_ATTRIBUTE_ID, EXISTING_SKU_ID, SIZE_ATTRIBUTE_ID);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证 SKU 创建要求目录管理权限，并以规范化规格、价格和状态写入商品聚合。
    void createRequiresCatalogManageAndCreatesCanonicalSku() throws Exception {
        // 保存request 测试夹具标识或固定输入，供本组用例复用。
        String request = createRequest("sku_write_new", "Silver", "L", 3);
        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/skus")
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType("application/json")
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content(request))
                // 断言 HTTP 响应为 401，身份未认证。
                .andExpect(status().isUnauthorized());

        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/skus")
                        // 为该请求附加指定的测试身份及权限。
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read")))
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType("application/json")
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content(request))
                // 断言 HTTP 响应为 403，当前身份没有访问权限。
                .andExpect(status().isForbidden());

        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/skus")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType("application/json")
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content(request))
                // 断言 HTTP 响应为 201，资源创建成功。
                .andExpect(status().isCreated())
                // 核对 Location 响应头指向新创建的资源地址。
                .andExpect(header().string("Location", Matchers.matchesPattern(
                        ".*/api/v1/admin/products/" + PRODUCT_ID + "/skus/[0-9]+")))
                // 核对MySQL 数据版本为 4。
                .andExpect(jsonPath("$.data.mysqlVersion").value(4))
                // 核对skus 的元素数量为 2。
                .andExpect(jsonPath("$.data.skus.length()").value(2))
                // 核对skus[1].code（编码）为 "SKU_WRITE_NEW"。
                .andExpect(jsonPath("$.data.skus[1].code").value("SKU_WRITE_NEW"))
                // 核对skus[1].specs.Color为 "Silver"。
                .andExpect(jsonPath("$.data.skus[1].specs.Color").value("Silver"))
                // 核对skus[1].price（销售价）为 "109.90"。
                .andExpect(jsonPath("$.data.skus[1].price").value("109.90"))
                // 核对skus[1].onSale（可售标记）为 true。
                .andExpect(jsonPath("$.data.skus[1].onSale").value(true));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证重复规格组合返回冲突，分类模板以外的规格属性返回参数错误。
    void createRejectsDuplicateCombinationAndUnknownTemplateAttribute() throws Exception {
        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/skus")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType("application/json")
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content(createRequest("SKU_WRITE_DUPLICATE", "Black", "M", 3)))
                // 断言 HTTP 响应为 409，版本或唯一性冲突。
                .andExpect(status().isConflict())
                // 核对统一响应码为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/skus")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType("application/json")
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {
                                  "skuCode":"SKU_WRITE_UNKNOWN",
                                  "specs":[{"attributeId":999999999,"value":"Unknown"}],
                                  "salePrice":"1.00","weightGrams":0,"productVersion":3
                                }
                                """))
                // 断言 HTTP 响应为 400，请求参数无效。
                .andExpect(status().isBadRequest())
                // 核对统一响应码为 "ERR-001"。
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证替换 SKU 同时校验 SKU 版本及商品版本，任一版本过期都不能写入。
    void replaceUsesSkuAndProductVersions() throws Exception {
        // 通过 MockMvc 执行PUT 测试请求，随后核对接口响应。
        mockMvc.perform(put("/api/v1/admin/products/" + PRODUCT_ID
                        + "/skus/" + EXISTING_SKU_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType("application/json")
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content(replaceRequest(2, 3)))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对MySQL 数据版本为 4。
                .andExpect(jsonPath("$.data.mysqlVersion").value(4))
                // 核对skus[0].code（编码）为 "SKU_WRITE_REPLACED"。
                .andExpect(jsonPath("$.data.skus[0].code").value("SKU_WRITE_REPLACED"))
                // 核对skus[0].price（销售价）为 "88.50"。
                .andExpect(jsonPath("$.data.skus[0].price").value("88.50"))
                // 核对skus[0].onSale（可售标记）为 false。
                .andExpect(jsonPath("$.data.skus[0].onSale").value(false))
                // 核对skus[0].version（乐观锁版本）为 3。
                .andExpect(jsonPath("$.data.skus[0].version").value(3));

        // 通过 MockMvc 执行PUT 测试请求，随后核对接口响应。
        mockMvc.perform(put("/api/v1/admin/products/" + PRODUCT_ID
                        + "/skus/" + EXISTING_SKU_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType("application/json")
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content(replaceRequest(3, 3)))
                // 断言 HTTP 响应为 409，版本或唯一性冲突。
                .andExpect(status().isConflict())
                // 核对统一响应码为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 通过 MockMvc 执行PUT 测试请求，随后核对接口响应。
        mockMvc.perform(put("/api/v1/admin/products/" + PRODUCT_ID
                        + "/skus/" + EXISTING_SKU_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType("application/json")
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content(replaceRequest(2, 4)))
                // 断言 HTTP 响应为 409，版本或唯一性冲突。
                .andExpect(status().isConflict())
                // 核对统一响应码为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证已停用且未产生交易引用的 SKU 可以软删除。
    void disabledUntradedSkuCanBeSoftDeleted() throws Exception {
        // 将测试SKU的启用或业务状态设为 'DISABLED'，构造对应筛选或写入前提。
        jdbcTemplate.update("UPDATE mall_sku SET status = 'DISABLED' WHERE id = ?",
                EXISTING_SKU_ID);

        // 通过 MockMvc 执行DELETE 测试请求，随后核对接口响应。
        mockMvc.perform(delete("/api/v1/admin/products/" + PRODUCT_ID
                        + "/skus/" + EXISTING_SKU_ID)
                        // 设置乐观锁版本查询参数，构造筛选、分页或乐观锁输入。
                        .queryParam("version", "2")
                        // 设置productVersion查询参数，构造筛选、分页或乐观锁输入。
                        .queryParam("productVersion", "3")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager()))
                // 断言 HTTP 响应为 204，删除成功且无响应数据。
                .andExpect(status().isNoContent());

        // 执行测试 SQL，构造本用例的数据库状态。
        Integer visible = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_sku WHERE id = ? AND deleted_at IS NULL",
                Integer.class,
                EXISTING_SKU_ID);
        org.assertj.core.api.Assertions.assertThat(visible).isZero();
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证已有订单引用的 SKU 禁止删除，应保留停用记录。
    void tradedSkuCannotBeDeletedAndMustRemainDisabled() throws Exception {
        // 将测试SKU的启用或业务状态设为 'DISABLED'，构造对应筛选或写入前提。
        jdbcTemplate.update("UPDATE mall_sku SET status = 'DISABLED' WHERE id = ?",
                EXISTING_SKU_ID);
        // 写入引用 SKU 的订单及订单项，验证已有交易记录时禁止删除 SKU。
        insertOrderReference();

        // 通过 MockMvc 执行DELETE 测试请求，随后核对接口响应。
        mockMvc.perform(delete("/api/v1/admin/products/" + PRODUCT_ID
                        + "/skus/" + EXISTING_SKU_ID)
                        // 设置乐观锁版本查询参数，构造筛选、分页或乐观锁输入。
                        .queryParam("version", "2")
                        // 设置productVersion查询参数，构造筛选、分页或乐观锁输入。
                        .queryParam("productVersion", "3")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager()))
                // 断言 HTTP 响应为 422，业务约束不允许本次操作。
                .andExpect(status().isUnprocessableEntity())
                // 核对统一响应码为 "ERR-007"。
                .andExpect(jsonPath("$.code").value("ERR-007"));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证在售商品尚不允许直接修改 SKU，避免绕过状态及索引事件流程。
    void onSaleProductRejectsSkuMutationUntilStateAndOutboxFlowExists() throws Exception {
        // 将测试商品的启用或业务状态设为 'ON_SALE'，构造对应筛选或写入前提。
        jdbcTemplate.update("UPDATE mall_product SET status = 'ON_SALE' WHERE id = ?", PRODUCT_ID);

        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/skus")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType("application/json")
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content(createRequest("SKU_WRITE_ON_SALE", "Silver", "L", 3)))
                // 断言 HTTP 响应为 422，业务约束不允许本次操作。
                .andExpect(status().isUnprocessableEntity())
                // 核对统一响应码为 "ERR-007"。
                .andExpect(jsonPath("$.code").value("ERR-007"));
    }

    // 写入引用 SKU 的订单及订单项，验证已有交易记录时禁止删除 SKU。
    private void insertOrderReference() {
        // 向隔离测试数据库写入订单夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_order
                  (id, order_no, user_id, status, subtotal, discount_amount,
                   shipping_fee, payable_amount, paid_amount, idempotency_key,
                   request_hash, preview_token_hash)
                VALUES (?, 'SKU-WRITE-ORDER', ?, 'PENDING_PAYMENT', 99.00, 0.00,
                        0.00, 99.00, 0.00, 'sku-write-order-key',
                        UNHEX(SHA2('sku-write-request', 256)),
                        UNHEX(SHA2('sku-write-preview', 256)))
                """, ORDER_ID, OPERATOR_ID);
        // 向隔离测试数据库写入订单项夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_order_item
                  (id, order_id, product_id, sku_id, product_no_snapshot,
                   sku_code_snapshot, title_snapshot, spec_snapshot,
                   unit_price, quantity, discount_amount, line_amount)
                VALUES (?, ?, ?, ?, 'SKU_WRITE_PRODUCT', 'SKU_WRITE_EXISTING',
                        'SKU write product', JSON_OBJECT('Color', 'Black'),
                        99.00, 1, 0.00, 99.00)
                """, ORDER_ITEM_ID, ORDER_ID, PRODUCT_ID, EXISTING_SKU_ID);
    }

    // 按传入字段组装创建请求 JSON，让成功、重复和无效输入场景共用请求格式。
    private String createRequest(String skuCode, String color, String size, long productVersion) {
        // 返回按传入字段填充的请求 JSON，保持字段和值的原始测试语义。
        return """
                {
                  "skuCode":"%s",
                  "barcode":" BAR-NEW ",
                  "specs":[
                    {"attributeId":%d,"value":"%s"},
                    {"attributeId":%d,"value":"%s"}
                  ],
                  "salePrice":"109.90",
                  "marketPrice":"129.00",
                  "weightGrams":450,
                  "enabled":true,
                  "sort":1,
                  "productVersion":%d
                }
                """.formatted(
                skuCode, COLOR_ATTRIBUTE_ID, color, SIZE_ATTRIBUTE_ID, size, productVersion);
    }

    // 组装同时携带 SKU 与商品版本号的替换请求，验证两层乐观锁。
    private String replaceRequest(long version, long productVersion) {
        // 返回按传入字段填充的请求 JSON，保持字段和值的原始测试语义。
        return """
                {
                  "skuCode":"sku_write_replaced",
                  "barcode":null,
                  "specs":[
                    {"attributeId":%d,"value":"Black"},
                    {"attributeId":%d,"value":"L"}
                  ],
                  "salePrice":"88.50",
                  "marketPrice":null,
                  "weightGrams":420,
                  "enabled":false,
                  "sort":2,
                  "version":%d,
                  "productVersion":%d
                }
                """.formatted(COLOR_ATTRIBUTE_ID, SIZE_ATTRIBUTE_ID, version, productVersion);
    }

    // 生成带操作人身份和 catalog:manage 权限的测试 JWT 请求处理器。
    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor manager() {
        // 返回可附加到请求上的测试 JWT 身份。
        return jwt()
                // 将 JWT 主体设为测试操作人 ID，供服务读取当前用户身份。
                .jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                // 为测试请求声明 catalog:manage 权限，使请求进入实际业务授权检查。
                .authorities(new SimpleGrantedAuthority("catalog:manage"));
    }

    private static byte[] sha256(String value) throws Exception {
        // 使用 SHA-256 生成测试规格哈希，与数据库规格唯一性规则一致。
        return MessageDigest.getInstance("SHA-256")
                // 对规范化规格文本的 UTF-8 字节计算 SHA-256 摘要。
                .digest(value.getBytes(StandardCharsets.UTF_8));
    }

    // 将固定测试字符串按 UTF-8 编码后转成 Base64，满足测试配置的密钥格式要求。
    private static String base64(String value) {
        // 返回固定输入的 UTF-8 Base64 编码，用于测试配置。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
