// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入 Hamcrest 匹配器 containsString，辅助检查响应内容和集合。
import static org.hamcrest.Matchers.containsString;
// 引入 Hamcrest 匹配器 not，辅助检查响应内容和集合。
import static org.hamcrest.Matchers.not;
// 引入测试请求身份或安全处理器 jwt。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 引入 GET 请求构造器，通过测试上下文调用 HTTP 接口。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 引入 响应体断言工具。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
// 验证后台商品详情接口的业务行为、错误边界及返回数据。
class AdminProductDetailIT {

    // 保存CATEGORY_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long CATEGORY_ID = 9_760_001L;
    // 保存BRAND_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long BRAND_ID = 9_760_002L;
    // 保存ATTRIBUTE_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long ATTRIBUTE_ID = 9_760_003L;
    // 保存OPERATOR_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long OPERATOR_ID = 9_760_004L;
    // 保存PRODUCT_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long PRODUCT_ID = 9_760_010L;
    // 保存DELETED_PRODUCT_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long DELETED_PRODUCT_ID = 9_760_011L;
    // 保存ENABLED_SKU_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long ENABLED_SKU_ID = 9_760_020L;
    // 保存DISABLED_SKU_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long DISABLED_SKU_ID = 9_760_021L;
    // 保存FILE_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long FILE_ID = 9_760_030L;
    // 保存MEDIA_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long MEDIA_ID = 9_760_031L;
    // 保存WAREHOUSE_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long WAREHOUSE_ID = 9_760_040L;
    // 保存INVENTORY_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long INVENTORY_ID = 9_760_041L;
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
            .withDatabaseName("smart_mall_admin_product_detail_it")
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
        // 按表之间的引用顺序清除本组测试夹具，供测试重建数据使用。
        deleteTestData();
        // 写入本组测试需要的分类、商品、身份及关联事实，固定响应排序和版本。
        insertFixtures();
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证后台详情必须经过目录权限检查，并返回包含启停 SKU、媒体和版本的可编辑商品聚合。
    void detailRequiresPermissionAndReturnsEditableAggregate() throws Exception {
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/products/" + PRODUCT_ID))
                // 断言 HTTP 响应为 401，身份未认证。
                .andExpect(status().isUnauthorized());

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/products/" + PRODUCT_ID).with(jwt()))
                // 断言 HTTP 响应为 403，当前身份没有访问权限。
                .andExpect(status().isForbidden())
                // 核对统一响应码为 "ERR-003"。
                .andExpect(jsonPath("$.code").value("ERR-003"));

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/products/" + PRODUCT_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(catalogManager()))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对ID为 Long.toString(PRODUCT_ID。
                .andExpect(jsonPath("$.data.id").value(Long.toString(PRODUCT_ID)))
                // 核对商品编号为 "TEST-ADMIN-DETAIL"。
                .andExpect(jsonPath("$.data.productNo").value("TEST-ADMIN-DETAIL"))
                // 核对标题为 "Draft product"。
                .andExpect(jsonPath("$.data.title").value("Draft product"))
                // 核对副标题为 "Editable subtitle"。
                .andExpect(jsonPath("$.data.subtitle").value("Editable subtitle"))
                // 核对品牌 ID为 Long.toString(BRAND_ID。
                .andExpect(jsonPath("$.data.brandId").value(Long.toString(BRAND_ID)))
                // 核对品牌名称为 "Draft brand"。
                .andExpect(jsonPath("$.data.brand").value("Draft brand"))
                // 核对分类 ID为 Long.toString(CATEGORY_ID。
                .andExpect(jsonPath("$.data.categoryId").value(Long.toString(CATEGORY_ID)))
                // 核对状态为 "DRAFT"。
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                // 核对MySQL 数据版本为 7。
                .andExpect(jsonPath("$.data.mysqlVersion").value(7))
                // 核对搜索索引版本为 3。
                .andExpect(jsonPath("$.data.esVersion").value(3))
                // 核对sellingPoints[0]为 "Quiet"。
                .andExpect(jsonPath("$.data.sellingPoints[0]").value("Quiet"))
                // 核对描述为 "Draft description"。
                .andExpect(jsonPath("$.data.description").value("Draft description"))
                // 核对使用摘要为 ""。
                .andExpect(jsonPath("$.data.usageSummary").value(""))
                // 核对封面访问地址为 。
                .andExpect(jsonPath("$.data.cover").value(
                        "/api/v1/admin/files/" + FILE_ID + "/content"))
                // 核对media[0].fileId（文件 ID）为 Long.toString(FILE_ID。
                .andExpect(jsonPath("$.data.media[0].fileId").value(Long.toString(FILE_ID)))
                // 核对media[0].main（主图标记）为 true。
                .andExpect(jsonPath("$.data.media[0].main").value(true))
                // 核对skus 的元素数量为 2。
                .andExpect(jsonPath("$.data.skus.length()").value(2))
                // 核对skus[0].id（ID）为 Long.toString(ENABLED_SKU_ID。
                .andExpect(jsonPath("$.data.skus[0].id").value(Long.toString(ENABLED_SKU_ID)))
                // 核对skus[0].specs.Color为 "Black"。
                .andExpect(jsonPath("$.data.skus[0].specs.Color").value("Black"))
                // 核对skus[0].stockHint（库存提示）为 6。
                .andExpect(jsonPath("$.data.skus[0].stockHint").value(6))
                // 核对skus[0].onSale（可售标记）为 true。
                .andExpect(jsonPath("$.data.skus[0].onSale").value(true))
                // 核对skus[0].version（乐观锁版本）为 4。
                .andExpect(jsonPath("$.data.skus[0].version").value(4))
                // 核对skus[1].onSale（可售标记）为 false。
                .andExpect(jsonPath("$.data.skus[1].onSale").value(false))
                // 核对specAxes[0].name（名称）为 "Color"。
                .andExpect(jsonPath("$.data.specAxes[0].name").value("Color"))
                // 核对specAxes[0].values[0]为 "Black"。
                .andExpect(jsonPath("$.data.specAxes[0].values[0]").value("Black"))
                // 核对specAxes[0].values[1]为 "White"。
                .andExpect(jsonPath("$.data.specAxes[0].values[1]").value("White"))
                // 确认响应体不包含应隐藏的对象存储路径、桶名或被过滤记录。
                .andExpect(content().string(not(containsString("smart-mall-admin-test"))))
                // 确认响应体不包含应隐藏的对象存储路径、桶名或被过滤记录。
                .andExpect(content().string(not(containsString("products/draft.png"))));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证后台详情拒绝非法 ID，并将不存在或软删除商品统一表现为资源不存在。
    void detailValidatesIdAndHidesMissingOrDeletedProducts() throws Exception {
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/products/not-an-id").with(catalogManager()))
                // 断言 HTTP 响应为 400，请求参数无效。
                .andExpect(status().isBadRequest())
                // 核对统一响应码为 "ERR-001"。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/products/" + DELETED_PRODUCT_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(catalogManager()))
                // 断言 HTTP 响应为 404，资源不存在或不可见。
                .andExpect(status().isNotFound())
                // 核对统一响应码为 "ERR-005"。
                .andExpect(jsonPath("$.code").value("ERR-005"));

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/products/9760999").with(catalogManager()))
                // 断言 HTTP 响应为 404，资源不存在或不可见。
                .andExpect(status().isNotFound())
                // 核对统一响应码为 "ERR-005"。
                .andExpect(jsonPath("$.code").value("ERR-005"));
    }

    // 生成目录管理员测试身份，供后台接口的授权请求复用。
    private org.springframework.test.web.servlet.request.RequestPostProcessor catalogManager() {
        // 返回可附加到请求上的测试 JWT 身份。
        return jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                // 为测试请求声明 catalog:manage 权限，使请求进入实际业务授权检查。
                .authorities(new SimpleGrantedAuthority("catalog:manage"));
    }

    // 写入本组测试需要的分类、商品、身份及关联事实，固定响应排序和版本。
    private void insertFixtures() {
        // 向隔离测试数据库写入分类夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, category_code, name, level, path, status)
                VALUES (?, 'TEST_ADMIN_DETAIL_CATEGORY', 'Draft category', 1, '/', 'DISABLED')
                """, CATEGORY_ID);
        // 向隔离测试数据库写入品牌夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_brand (id, brand_code, name, status)
                VALUES (?, 'TEST_ADMIN_DETAIL_BRAND', 'Draft brand', 'DISABLED')
                """, BRAND_ID);
        // 向隔离测试数据库写入属性夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_attribute (id, attribute_code, name, value_type, status)
                VALUES (?, 'TEST_ADMIN_DETAIL_COLOR', 'Color', 'OPTION', 'ENABLED')
                """, ATTRIBUTE_ID);
        // 向隔离测试数据库写入用户夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'admin_product_detail_operator', '$2a$12$test-only-unused-hash',
                        'Admin product detail operator', 'ACTIVE')
                """, OPERATOR_ID);
        // 向隔离测试数据库写入用户角色关联夹具，供当前场景读取或修改。
        jdbcTemplate.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",
                OPERATOR_ID);
        // 向隔离测试数据库写入商品夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, brand_id, title, subtitle, selling_points,
                   detail_html, service_policy, status, version, search_version,
                   created_by, updated_by, updated_at)
                VALUES (?, 'TEST-ADMIN-DETAIL', ?, ?, 'Draft product', 'Editable subtitle',
                        JSON_ARRAY('Quiet', 'Portable'), 'Draft description', 'One year',
                        'DRAFT', 7, 3, ?, ?, '2026-09-27 15:00:00')
                """, PRODUCT_ID, CATEGORY_ID, BRAND_ID, OPERATOR_ID, OPERATOR_ID);
        // 向隔离测试数据库写入商品夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by, deleted_at)
                VALUES (?, 'TEST-ADMIN-DETAIL-DELETED', ?, 'Deleted product', 'DRAFT', ?, ?,
                        '2026-09-27 15:01:00')
                """, DELETED_PRODUCT_ID, CATEGORY_ID, OPERATOR_ID, OPERATOR_ID);
        // 根据传入价格、状态和规格哈希种子写入一个 SKU 测试夹具。
        insertSku(ENABLED_SKU_ID, "TEST-ADMIN-DETAIL-BLACK", "black", "599.00",
                "699.00", 350, "ENABLED", 0, 4);
        // 根据传入价格、状态和规格哈希种子写入一个 SKU 测试夹具。
        insertSku(DISABLED_SKU_ID, "TEST-ADMIN-DETAIL-WHITE", "white", "579.00",
                null, 360, "DISABLED", 1, 2);
        // 向隔离测试数据库写入SKU 规格关联夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_sku_spec (sku_id, attribute_id, option_code, value_text, sort_order)
                VALUES (?, ?, 'BLACK', 'Black', 0), (?, ?, 'WHITE', 'White', 0)
                """, ENABLED_SKU_ID, ATTRIBUTE_ID, DISABLED_SKU_ID, ATTRIBUTE_ID);
        // 向隔离测试数据库写入仓库夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse (id, warehouse_code, name, status)
                VALUES (?, 'TEST_ADMIN_DETAIL_WH', 'Detail warehouse', 'ENABLED')
                """, WAREHOUSE_ID);
        // 向隔离测试数据库写入库存夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_inventory
                  (id, warehouse_id, sku_id, on_hand_qty, reserved_qty, version)
                VALUES (?, ?, ?, 8, 2, 1)
                """, INVENTORY_ID, WAREHOUSE_ID, ENABLED_SKU_ID);
        // 向隔离测试数据库写入文件对象夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES (?, 'smart-mall-admin-test', 'products/draft.png', 'draft.png',
                        'image/png', 128, UNHEX(SHA2('admin-detail-media', 256)),
                        'PRODUCT_MEDIA', 'ACTIVE', ?)
                """, FILE_ID, OPERATOR_ID);
        // 向隔离测试数据库写入商品媒体关联夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order, alt_text)
                VALUES (?, ?, ?, 'IMAGE', 1, 0, 'Draft product image')
                """, MEDIA_ID, PRODUCT_ID, FILE_ID);
    }

    // 根据传入价格、状态和规格哈希种子写入一个 SKU 测试夹具。
    private void insertSku(long id, String code, String hashSeed, String price,
            // 保存marketPrice 测试夹具标识或固定输入，供本组用例复用。
            String marketPrice, int weightGrams, String status, int sort, int version) {
        // 向隔离测试数据库写入SKU夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, market_price,
                   weight_grams, status, sort_order, version)
                VALUES (?, ?, ?, JSON_OBJECT(), UNHEX(SHA2(?, 256)), ?, ?, ?, ?, ?, ?)
                """, id, PRODUCT_ID, code, hashSeed, price, marketPrice, weightGrams,
                status, sort, version);
    }

    // 按表之间的引用顺序清除本组测试夹具，供测试重建数据使用。
    private void deleteTestData() {
        // 仅按本组测试条件清除商品媒体关联夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE id = ?", MEDIA_ID);
        // 仅按本组测试条件清除文件对象夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id = ?", FILE_ID);
        // 仅按本组测试条件清除库存夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE id = ?", INVENTORY_ID);
        // 仅按本组测试条件清除仓库夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id = ?", WAREHOUSE_ID);
        // 仅按本组测试条件清除SKU 规格关联夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_sku_spec WHERE sku_id IN (?, ?)",
                ENABLED_SKU_ID, DISABLED_SKU_ID);
        // 仅按本组测试条件清除SKU夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id IN (?, ?)",
                ENABLED_SKU_ID, DISABLED_SKU_ID);
        // 仅按本组测试条件清除商品夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_product WHERE id IN (?, ?)",
                PRODUCT_ID, DELETED_PRODUCT_ID);
        // 仅按本组测试条件清除属性夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_attribute WHERE id = ?", ATTRIBUTE_ID);
        // 仅按本组测试条件清除品牌夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_brand WHERE id = ?", BRAND_ID);
        // 仅按本组测试条件清除分类夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        // 仅按本组测试条件清除用户角色关联夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        // 仅按本组测试条件清除用户夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
    }

    // 将固定测试字符串按 UTF-8 编码后转成 Base64，满足测试配置的密钥格式要求。
    private static String base64(String value) {
        // 返回固定输入的 UTF-8 Base64 编码，用于测试配置。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
