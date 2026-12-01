// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入 Hamcrest 匹配器 containsString，辅助检查响应内容和集合。
import static org.hamcrest.Matchers.containsString;
// 引入 Hamcrest 匹配器 not，辅助检查响应内容和集合。
import static org.hamcrest.Matchers.not;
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
// 验证匿名商品详情接口的业务行为、错误边界及返回数据。
class PublicProductDetailIT {

    // 保存CATEGORY_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long CATEGORY_ID = 9_730_001L;
    // 保存BRAND_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long BRAND_ID = 9_730_002L;
    // 保存OPERATOR_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long OPERATOR_ID = 9_730_003L;
    // 保存PRODUCT_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long PRODUCT_ID = 9_730_004L;
    // 保存OFF_SALE_PRODUCT_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long OFF_SALE_PRODUCT_ID = 9_730_005L;
    // 保存COLOR_ATTRIBUTE_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long COLOR_ATTRIBUTE_ID = 9_730_006L;
    // 保存DRIVER_ATTRIBUTE_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long DRIVER_ATTRIBUTE_ID = 9_730_007L;
    // 保存SKU_BLACK_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long SKU_BLACK_ID = 9_730_008L;
    // 保存SKU_SILVER_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long SKU_SILVER_ID = 9_730_009L;
    // 保存SKU_DISABLED_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long SKU_DISABLED_ID = 9_730_010L;
    // 保存MAIN_FILE_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long MAIN_FILE_ID = 9_730_011L;
    // 保存SECOND_FILE_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long SECOND_FILE_ID = 9_730_012L;
    // 保存FAILED_FILE_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long FAILED_FILE_ID = 9_730_013L;
    // 保存WAREHOUSE_A_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long WAREHOUSE_A_ID = 9_730_014L;
    // 保存WAREHOUSE_B_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long WAREHOUSE_B_ID = 9_730_015L;
    // 保存DISABLED_WAREHOUSE_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long DISABLED_WAREHOUSE_ID = 9_730_016L;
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
            .withDatabaseName("smart_mall_product_detail_it")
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
        // 写入公开详情所需分类、品牌、商品属性和上下架商品夹具。
        insertCatalogFixtures();
        // 创建不同颜色和启停状态的 SKU 及规格关联，用于公开详情的筛选断言。
        insertSkuFixtures();
        // 写入可用及失败文件和商品媒体关联，验证详情页只输出可访问媒体。
        insertMediaFixtures();
        // 创建启用、停用仓库与库存记录，验证库存提示只统计可用仓库。
        insertInventoryFixtures();
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证匿名用户可读取已发布商品，响应按前端结构聚合价格、图片、规格、SKU 和库存提示。
    void anonymousDetailReturnsPublishedAggregateInFrontendShape() throws Exception {
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/products/" + PRODUCT_ID))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对ID为 Long.toString(PRODUCT_ID。
                .andExpect(jsonPath("$.data.id").value(Long.toString(PRODUCT_ID)))
                // 核对标题为 "Test headphones"。
                .andExpect(jsonPath("$.data.title").value("Test headphones"))
                // 核对品牌名称为 "Test brand"。
                .andExpect(jsonPath("$.data.brand").value("Test brand"))
                // 核对销售价为 "899.00"。
                .andExpect(jsonPath("$.data.price").value("899.00"))
                // 核对可售标记为 true。
                .andExpect(jsonPath("$.data.onSale").value(true))
                // 核对分类 ID为 Long.toString(CATEGORY_ID。
                .andExpect(jsonPath("$.data.categoryId").value(Long.toString(CATEGORY_ID)))
                // 核对分类名称为 "Test audio"。
                .andExpect(jsonPath("$.data.categoryName").value("Test audio"))
                // 核对副标题为 "Public detail subtitle"。
                .andExpect(jsonPath("$.data.subtitle").value("Public detail subtitle"))
                // 核对sellingPoints[0]为 "Noise cancelling"。
                .andExpect(jsonPath("$.data.sellingPoints[0]").value("Noise cancelling"))
                // 核对描述为 "<p>Published detail</p>"。
                .andExpect(jsonPath("$.data.description").value("<p>Published detail</p>"))
                // 核对使用摘要为 ""。
                .andExpect(jsonPath("$.data.usageSummary").value(""))
                // 核对售后政策为 "Policy from product data"。
                .andExpect(jsonPath("$.data.servicePolicy").value("Policy from product data"))
                // 核对封面访问地址为 。
                .andExpect(jsonPath("$.data.cover").value(
                        "/api/v1/files/" + MAIN_FILE_ID + "/content"))
                // 核对images[0]为 。
                .andExpect(jsonPath("$.data.images[0]").value(
                        "/api/v1/files/" + MAIN_FILE_ID + "/content"))
                // 核对images[1]为 。
                .andExpect(jsonPath("$.data.images[1]").value(
                        "/api/v1/files/" + SECOND_FILE_ID + "/content"))
                // 核对images 的元素数量为 2。
                .andExpect(jsonPath("$.data.images.length()").value(2))
                // 核对specsTable[0].label（参数名称）为 "Driver"。
                .andExpect(jsonPath("$.data.specsTable[0].label").value("Driver"))
                // 核对specsTable[0].value（字段值）为 "40 mm"。
                .andExpect(jsonPath("$.data.specsTable[0].value").value("40 mm"))
                // 核对skus 的元素数量为 2。
                .andExpect(jsonPath("$.data.skus.length()").value(2))
                // 核对skus[0].id（ID）为 Long.toString(SKU_BLACK_ID。
                .andExpect(jsonPath("$.data.skus[0].id").value(Long.toString(SKU_BLACK_ID)))
                // 核对skus[0].specs.Color为 "Black"。
                .andExpect(jsonPath("$.data.skus[0].specs.Color").value("Black"))
                // 核对skus[0].stockHint（库存提示）为 8。
                .andExpect(jsonPath("$.data.skus[0].stockHint").value(8))
                // 核对skus[0].onSale（可售标记）为 true。
                .andExpect(jsonPath("$.data.skus[0].onSale").value(true))
                // 核对skus[1].stockHint（库存提示）为 0。
                .andExpect(jsonPath("$.data.skus[1].stockHint").value(0))
                // 核对specAxes[0].name（名称）为 "Color"。
                .andExpect(jsonPath("$.data.specAxes[0].name").value("Color"))
                // 核对specAxes[0].values[0]为 "Black"。
                .andExpect(jsonPath("$.data.specAxes[0].values[0]").value("Black"))
                // 核对specAxes[0].values[1]为 "Silver"。
                .andExpect(jsonPath("$.data.specAxes[0].values[1]").value("Silver"))
                // 确认响应体不包含应隐藏的对象存储路径、桶名或被过滤记录。
                .andExpect(content().string(not(containsString("private/products/"))))
                // 确认响应体不包含应隐藏的对象存储路径、桶名或被过滤记录。
                .andExpect(content().string(not(containsString("smart-mall-test"))));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证公开详情拒绝非法或超范围 ID，并隐藏下架或软删除商品。
    void detailRejectsInvalidIdAndHidesUnavailableProducts() throws Exception {
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/products/not-an-id"))
                // 断言 HTTP 响应为 400，请求参数无效。
                .andExpect(status().isBadRequest())
                // 核对统一响应码为 "ERR-001"。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/products/" + OFF_SALE_PRODUCT_ID))
                // 断言 HTTP 响应为 404，资源不存在或不可见。
                .andExpect(status().isNotFound())
                // 核对统一响应码为 "ERR-005"。
                .andExpect(jsonPath("$.code").value("ERR-005"));

        // 修改商品的软删除标记，模拟删除或恢复后的可见性。
        jdbcTemplate.update("UPDATE mall_product SET deleted_at = CURRENT_TIMESTAMP(3) WHERE id = ?",
                PRODUCT_ID);
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/products/" + PRODUCT_ID))
                // 断言 HTTP 响应为 404，资源不存在或不可见。
                .andExpect(status().isNotFound())
                // 核对统一响应码为 "ERR-005"。
                .andExpect(jsonPath("$.code").value("ERR-005"));

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/products/18446744073709551615"))
                // 断言 HTTP 响应为 400，请求参数无效。
                .andExpect(status().isBadRequest())
                // 核对统一响应码为 "ERR-001"。
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证公开详情过滤停用 SKU、失败媒体和停用仓库的库存。
    void detailOmitsDisabledSkusFailedMediaAndDisabledWarehouseStock() throws Exception {
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/products/" + PRODUCT_ID))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对skus 的元素数量为 2。
                .andExpect(jsonPath("$.data.skus.length()").value(2))
                // 确认响应体不包含应隐藏的对象存储路径、桶名或被过滤记录。
                .andExpect(content().string(not(containsString(Long.toString(SKU_DISABLED_ID)))))
                // 确认响应体不包含应隐藏的对象存储路径、桶名或被过滤记录。
                .andExpect(content().string(not(containsString(Long.toString(FAILED_FILE_ID)))))
                // 核对skus[0].stockHint（库存提示）为 8。
                .andExpect(jsonPath("$.data.skus[0].stockHint").value(8));
    }

    // 写入公开详情所需分类、品牌、商品属性和上下架商品夹具。
    private void insertCatalogFixtures() {
        // 向隔离测试数据库写入分类夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, category_code, name, level, path, status)
                VALUES (?, 'TEST_PRODUCT_DETAIL_CATEGORY', 'Test audio', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        // 向隔离测试数据库写入品牌夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_brand
                  (id, brand_code, name, status)
                VALUES (?, 'TEST_PRODUCT_DETAIL_BRAND', 'Test brand', 'ENABLED')
                """, BRAND_ID);
        // 向隔离测试数据库写入用户夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'product_detail_operator', '$2a$12$test-only-unused-hash',
                        'Product detail operator', 'ACTIVE')
                """, OPERATOR_ID);
        // 向隔离测试数据库写入属性夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_attribute
                  (id, attribute_code, name, value_type, status)
                VALUES (?, 'TEST_COLOR', 'Color', 'TEXT', 'ENABLED')
                """, COLOR_ATTRIBUTE_ID);
        // 向隔离测试数据库写入属性夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_attribute
                  (id, attribute_code, name, value_type, unit, status)
                VALUES (?, 'TEST_DRIVER', 'Driver', 'NUMBER', 'mm', 'ENABLED')
                """, DRIVER_ATTRIBUTE_ID);
        // 向隔离测试数据库写入商品夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, brand_id, title, subtitle, selling_points,
                   detail_html, service_policy, status, created_by, updated_by)
                VALUES (?, 'TEST-PUBLIC-DETAIL', ?, ?, 'Test headphones',
                        'Public detail subtitle', JSON_ARRAY('Noise cancelling', 'Long battery'),
                        '<p>Published detail</p>', 'Policy from product data',
                        'ON_SALE', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, BRAND_ID, OPERATOR_ID, OPERATOR_ID);
        // 向隔离测试数据库写入商品夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, brand_id, title, status, created_by, updated_by)
                VALUES (?, 'TEST-OFF-SALE-DETAIL', ?, ?, 'Off sale detail',
                        'OFF_SALE', ?, ?)
                """, OFF_SALE_PRODUCT_ID, CATEGORY_ID, BRAND_ID, OPERATOR_ID, OPERATOR_ID);
        // 向隔离测试数据库写入商品属性值夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product_attribute
                  (id, product_id, attribute_id, value_num, sort_order)
                VALUES (?, ?, ?, 40.000000, 0)
                """, 9_730_101L, PRODUCT_ID, DRIVER_ATTRIBUTE_ID);
    }

    // 创建不同颜色和启停状态的 SKU 及规格关联，用于公开详情的筛选断言。
    private void insertSkuFixtures() {
        // 向隔离测试数据库写入SKU夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status, sort_order)
                VALUES
                  (?, ?, 'TEST-DETAIL-BLACK', JSON_OBJECT('Color', 'Black'),
                   UNHEX(SHA2('detail-black', 256)), 899.00, 'ENABLED', 0),
                  (?, ?, 'TEST-DETAIL-SILVER', JSON_OBJECT('Color', 'Silver'),
                   UNHEX(SHA2('detail-silver', 256)), 1099.00, 'ENABLED', 1),
                  (?, ?, 'TEST-DETAIL-DISABLED', JSON_OBJECT('Color', 'Hidden'),
                   UNHEX(SHA2('detail-disabled', 256)), 1.00, 'DISABLED', 2)
                """, SKU_BLACK_ID, PRODUCT_ID, SKU_SILVER_ID, PRODUCT_ID,
                SKU_DISABLED_ID, PRODUCT_ID);
        // 向隔离测试数据库写入SKU 规格关联夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_sku_spec
                  (sku_id, attribute_id, value_text, sort_order)
                VALUES
                  (?, ?, 'Black', 0),
                  (?, ?, 'Silver', 0),
                  (?, ?, 'Hidden', 0)
                """, SKU_BLACK_ID, COLOR_ATTRIBUTE_ID,
                SKU_SILVER_ID, COLOR_ATTRIBUTE_ID,
                SKU_DISABLED_ID, COLOR_ATTRIBUTE_ID);
    }

    // 写入可用及失败文件和商品媒体关联，验证详情页只输出可访问媒体。
    private void insertMediaFixtures() {
        // 向隔离测试数据库写入文件对象夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES
                  (?, 'smart-mall-test', 'private/products/main.png', 'main.png',
                   'image/png', 128, UNHEX(SHA2('detail-main', 256)),
                   'PRODUCT_MEDIA', 'ACTIVE', ?),
                  (?, 'smart-mall-test', 'private/products/second.png', 'second.png',
                   'image/png', 128, UNHEX(SHA2('detail-second', 256)),
                   'PRODUCT_MEDIA', 'ACTIVE', ?),
                  (?, 'smart-mall-test', 'private/products/failed.png', 'failed.png',
                   'image/png', 128, UNHEX(SHA2('detail-failed', 256)),
                   'PRODUCT_MEDIA', 'FAILED', ?)
                """, MAIN_FILE_ID, OPERATOR_ID, SECOND_FILE_ID, OPERATOR_ID,
                FAILED_FILE_ID, OPERATOR_ID);
        // 向隔离测试数据库写入商品媒体关联夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order, alt_text)
                VALUES
                  (?, ?, ?, 'IMAGE', 1, 10, 'Main'),
                  (?, ?, ?, 'IMAGE', 0, 0, 'Second'),
                  (?, ?, ?, 'IMAGE', 0, 20, 'Failed')
                """, 9_730_201L, PRODUCT_ID, MAIN_FILE_ID,
                9_730_202L, PRODUCT_ID, SECOND_FILE_ID,
                9_730_203L, PRODUCT_ID, FAILED_FILE_ID);
    }

    // 创建启用、停用仓库与库存记录，验证库存提示只统计可用仓库。
    private void insertInventoryFixtures() {
        // 向隔离测试数据库写入仓库夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse (id, warehouse_code, name, status)
                VALUES
                  (?, 'TEST_DETAIL_WH_A', 'Warehouse A', 'ENABLED'),
                  (?, 'TEST_DETAIL_WH_B', 'Warehouse B', 'ENABLED'),
                  (?, 'TEST_DETAIL_WH_DISABLED', 'Disabled warehouse', 'DISABLED')
                """, WAREHOUSE_A_ID, WAREHOUSE_B_ID, DISABLED_WAREHOUSE_ID);
        // 向隔离测试数据库写入库存夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_inventory
                  (id, warehouse_id, sku_id, on_hand_qty, reserved_qty)
                VALUES
                  (?, ?, ?, 7, 2),
                  (?, ?, ?, 4, 1),
                  (?, ?, ?, 100, 0)
                """, 9_730_301L, WAREHOUSE_A_ID, SKU_BLACK_ID,
                9_730_302L, WAREHOUSE_B_ID, SKU_BLACK_ID,
                9_730_303L, DISABLED_WAREHOUSE_ID, SKU_BLACK_ID);
    }

    // 按表之间的引用顺序清除本组测试夹具，供测试重建数据使用。
    private void deleteTestData() {
        // 仅按本组测试条件清除库存夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE id BETWEEN ? AND ?",
                9_730_301L, 9_730_303L);
        // 仅按本组测试条件清除仓库夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id IN (?, ?, ?)",
                WAREHOUSE_A_ID, WAREHOUSE_B_ID, DISABLED_WAREHOUSE_ID);
        // 仅按本组测试条件清除商品媒体关联夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE id BETWEEN ? AND ?",
                9_730_201L, 9_730_203L);
        // 仅按本组测试条件清除文件对象夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id IN (?, ?, ?)",
                MAIN_FILE_ID, SECOND_FILE_ID, FAILED_FILE_ID);
        // 仅按本组测试条件清除SKU 规格关联夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_sku_spec WHERE sku_id IN (?, ?, ?)",
                SKU_BLACK_ID, SKU_SILVER_ID, SKU_DISABLED_ID);
        // 仅按本组测试条件清除商品属性值夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_product_attribute WHERE id = ?", 9_730_101L);
        // 仅按本组测试条件清除SKU夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id IN (?, ?, ?)",
                SKU_BLACK_ID, SKU_SILVER_ID, SKU_DISABLED_ID);
        // 仅按本组测试条件清除商品夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_product WHERE id IN (?, ?)",
                PRODUCT_ID, OFF_SALE_PRODUCT_ID);
        // 仅按本组测试条件清除属性夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_attribute WHERE id IN (?, ?)",
                COLOR_ATTRIBUTE_ID, DRIVER_ATTRIBUTE_ID);
        // 仅按本组测试条件清除品牌夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_brand WHERE id = ?", BRAND_ID);
        // 仅按本组测试条件清除用户夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
        // 仅按本组测试条件清除分类夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
    }

    // 将固定测试字符串按 UTF-8 编码后转成 Base64，满足测试配置的密钥格式要求。
    private static String base64(String value) {
        // 返回固定输入的 UTF-8 Base64 编码，用于测试配置。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
