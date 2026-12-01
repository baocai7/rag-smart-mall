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
// 引入 MediaType，支持本组测试的输入构造或结果核对。
import org.springframework.http.MediaType;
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
// 验证后台商品媒体写入接口的业务行为、错误边界及返回数据。
class AdminProductMediaWriteIT {

    // 保存CATEGORY_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long CATEGORY_ID = 9_790_001L;
    // 保存OPERATOR_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long OPERATOR_ID = 9_790_002L;
    // 保存PRODUCT_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long PRODUCT_ID = 9_790_010L;
    // 保存MAIN_FILE_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long MAIN_FILE_ID = 9_790_020L;
    // 保存SECOND_FILE_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long SECOND_FILE_ID = 9_790_021L;
    // 保存PDF_FILE_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long PDF_FILE_ID = 9_790_022L;
    // 保存INACTIVE_FILE_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long INACTIVE_FILE_ID = 9_790_023L;
    // 保存MAIN_MEDIA_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long MAIN_MEDIA_ID = 9_790_030L;
    // 保存SECOND_MEDIA_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long SECOND_MEDIA_ID = 9_790_031L;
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
            .withDatabaseName("smart_mall_admin_product_media_write_it")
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
        // 清除本组媒体关联、文件和商品等夹具，避免唯一键和外键影响下个用例。
        deleteFixtures();
        // 写入本组测试需要的分类、商品、身份及关联事实，固定响应排序和版本。
        insertFixtures();
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证媒体创建需要目录管理权限，并在同一写入流程中切换唯一主图及递增商品版本。
    void createRequiresPermissionAndAtomicallySwitchesMainImage() throws Exception {
        // 保存request 测试夹具标识或固定输入，供本组用例复用。
        String request = createRequest(SECOND_FILE_ID, "IMAGE", true, 1, "New cover", 4);

        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/media")
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content(request))
                // 断言 HTTP 响应为 401，身份未认证。
                .andExpect(status().isUnauthorized());

        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/media")
                        // 为该请求附加指定的测试身份及权限。
                        .with(jwt())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content(request))
                // 断言 HTTP 响应为 403，当前身份没有访问权限。
                .andExpect(status().isForbidden())
                // 核对统一响应码为 "ERR-003"。
                .andExpect(jsonPath("$.code").value("ERR-003"));

        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/media")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content(request))
                // 断言 HTTP 响应为 201，资源创建成功。
                .andExpect(status().isCreated())
                // 核对 Location 响应头指向新创建的资源地址。
                .andExpect(header().string("Location",
                        "http://localhost/api/v1/admin/products/" + PRODUCT_ID
                                + "/media/" + SECOND_FILE_ID))
                // 核对MySQL 数据版本为 5。
                .andExpect(jsonPath("$.data.mysqlVersion").value(5))
                // 选择响应中的media[0].fileId（文件 ID），核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath("$.data.media[0].fileId")
                        // 将所选响应字段与本场景预期值比较。
                        .value(Long.toString(SECOND_FILE_ID)))
                // 核对media[0].main（主图标记）为 true。
                .andExpect(jsonPath("$.data.media[0].main").value(true))
                // 选择响应中的media[1].fileId（文件 ID），核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath("$.data.media[1].fileId")
                        // 将所选响应字段与本场景预期值比较。
                        .value(Long.toString(MAIN_FILE_ID)))
                // 核对media[1].main（主图标记）为 false。
                .andExpect(jsonPath("$.data.media[1].main").value(false));

        assertCount("SELECT COUNT(*) FROM mall_product_media WHERE product_id = ?", 2, PRODUCT_ID);
        assertCount("SELECT COUNT(*) FROM mall_product_media WHERE product_id = ? AND is_main = 1",
                1, PRODUCT_ID);
        assertCount("SELECT COUNT(*) FROM mall_product WHERE id = ? AND version = 5", 1, PRODUCT_ID);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证媒体替换可修改排序、替代文本和主图选择，并递增商品版本。
    void replaceUpdatesOrderAltTextAndMainSelection() throws Exception {
        // 增加第二个媒体关联，以验证主图切换、替换和删除后的剩余数据。
        insertSecondAssociation();

        // 通过 MockMvc 执行PUT 测试请求，随后核对接口响应。
        mockMvc.perform(put("/api/v1/admin/products/" + PRODUCT_ID
                        + "/media/" + SECOND_FILE_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {
                                  "mediaType":"image",
                                  "main":true,
                                  "sort":0,
                                  "altText":"  Replacement cover  ",
                                  "productVersion":4
                                }
                                """))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对MySQL 数据版本为 5。
                .andExpect(jsonPath("$.data.mysqlVersion").value(5))
                // 选择响应中的media[0].fileId（文件 ID），核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath("$.data.media[0].fileId")
                        // 将所选响应字段与本场景预期值比较。
                        .value(Long.toString(SECOND_FILE_ID)))
                // 核对media[0].altText（媒体替代文本）为 "Replacement cover"。
                .andExpect(jsonPath("$.data.media[0].altText").value("Replacement cover"));

        assertCount("SELECT COUNT(*) FROM mall_product_media WHERE product_id = ? AND is_main = 1",
                1, PRODUCT_ID);
        assertCount("SELECT COUNT(*) FROM mall_product_media WHERE product_id = ? AND file_id = ?"
                        + " AND is_main = 1 AND sort_order = 0 AND alt_text = 'Replacement cover'",
                1, PRODUCT_ID, SECOND_FILE_ID);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证删除商品媒体仅移除关联，保留底层文件对象。
    void deleteOnlyRemovesAssociationAndPreservesFileObject() throws Exception {
        // 增加第二个媒体关联，以验证主图切换、替换和删除后的剩余数据。
        insertSecondAssociation();

        // 通过 MockMvc 执行DELETE 测试请求，随后核对接口响应。
        mockMvc.perform(delete("/api/v1/admin/products/" + PRODUCT_ID
                        + "/media/" + SECOND_FILE_ID)
                        // 设置productVersion查询参数，构造筛选、分页或乐观锁输入。
                        .queryParam("productVersion", "4")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager()))
                // 断言 HTTP 响应为 204，删除成功且无响应数据。
                .andExpect(status().isNoContent());

        assertCount("SELECT COUNT(*) FROM mall_product_media WHERE product_id = ? AND file_id = ?",
                0, PRODUCT_ID, SECOND_FILE_ID);
        assertCount("SELECT COUNT(*) FROM sys_file_object WHERE id = ? AND status = 'ACTIVE'",
                1, SECOND_FILE_ID);
        assertCount("SELECT COUNT(*) FROM mall_product WHERE id = ? AND version = 5", 1, PRODUCT_ID);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证非图片类型、不可用文件及重复文件关联分别被正确拒绝。
    void invalidFileTypeInactiveFileAndDuplicateAssociationAreRejected() throws Exception {
        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/media")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content(createRequest(INACTIVE_FILE_ID, "IMAGE", false, 1, null, 4)))
                // 断言 HTTP 响应为 404，资源不存在或不可见。
                .andExpect(status().isNotFound())
                // 核对统一响应码为 "ERR-005"。
                .andExpect(jsonPath("$.code").value("ERR-005"));

        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/media")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content(createRequest(SECOND_FILE_ID, "DOCUMENT", false, 1, null, 4)))
                // 断言 HTTP 响应为 400，请求参数无效。
                .andExpect(status().isBadRequest())
                // 核对统一响应码为 "ERR-001"。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/media")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content(createRequest(MAIN_FILE_ID, "IMAGE", true, 0, null, 4)))
                // 断言 HTTP 响应为 409，版本或唯一性冲突。
                .andExpect(status().isConflict())
                // 核对统一响应码为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        assertCount("SELECT COUNT(*) FROM mall_product WHERE id = ? AND version = 4", 1, PRODUCT_ID);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证过期商品版本返回冲突，在售商品的媒体写入被业务规则拒绝。
    void staleVersionAndOnSaleProductAreRejected() throws Exception {
        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/media")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content(createRequest(SECOND_FILE_ID, "IMAGE", false, 1, null, 3)))
                // 断言 HTTP 响应为 409，版本或唯一性冲突。
                .andExpect(status().isConflict())
                // 核对统一响应码为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 将测试商品的启用或业务状态设为 'ON_SALE'，构造对应筛选或写入前提。
        jdbcTemplate.update("UPDATE mall_product SET status = 'ON_SALE' WHERE id = ?", PRODUCT_ID);
        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/media")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content(createRequest(SECOND_FILE_ID, "IMAGE", false, 1, null, 4)))
                // 断言 HTTP 响应为 422，业务约束不允许本次操作。
                .andExpect(status().isUnprocessableEntity())
                // 核对统一响应码为 "ERR-007"。
                .andExpect(jsonPath("$.code").value("ERR-007"));
    }

    // 生成带操作人身份和 catalog:manage 权限的测试 JWT 请求处理器。
    private org.springframework.test.web.servlet.request.RequestPostProcessor manager() {
        // 返回可附加到请求上的测试 JWT 身份。
        return jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                // 为测试请求声明 catalog:manage 权限，使请求进入实际业务授权检查。
                .authorities(new SimpleGrantedAuthority("catalog:manage"));
    }

    // 按传入字段组装创建请求 JSON，让成功、重复和无效输入场景共用请求格式。
    private String createRequest(long fileId, String type, boolean main, int sort,
            // 保存altText 测试夹具标识或固定输入，供本组用例复用。
            String altText, long productVersion) {
        // 保存alt 测试夹具标识或固定输入，供本组用例复用。
        String alt = altText == null ? "null" : "\"" + altText + "\"";
        // 返回按传入字段填充的请求 JSON，保持字段和值的原始测试语义。
        return """
                {
                  "fileId":"%d",
                  "mediaType":"%s",
                  "main":%s,
                  "sort":%d,
                  "altText":%s,
                  "productVersion":%d
                }
                """.formatted(fileId, type, main, sort, alt, productVersion);
    }

    // 写入本组测试需要的分类、商品、身份及关联事实，固定响应排序和版本。
    private void insertFixtures() {
        // 向隔离测试数据库写入分类夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_category (id, category_code, name, level, path, status)
                VALUES (?, 'MEDIA_WRITE_CATEGORY', 'Media write category', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        // 向隔离测试数据库写入用户夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'media_write_operator', '$2a$12$test-only-unused-hash',
                        'Media write operator', 'ACTIVE')
                """, OPERATOR_ID);
        // 向隔离测试数据库写入用户角色关联夹具，供当前场景读取或修改。
        jdbcTemplate.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",
                OPERATOR_ID);
        // 向隔离测试数据库写入商品夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, version, created_by, updated_by)
                VALUES (?, 'MEDIA-WRITE-PRODUCT', ?, 'Media write product', 'DRAFT', 4, ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, OPERATOR_ID, OPERATOR_ID);
        // 创建具有指定 MIME 类型和状态的文件夹具，用于检验媒体文件可用性。
        insertFile(MAIN_FILE_ID, "main.png", "image/png", "ACTIVE");
        // 创建具有指定 MIME 类型和状态的文件夹具，用于检验媒体文件可用性。
        insertFile(SECOND_FILE_ID, "second.webp", "image/webp", "ACTIVE");
        // 创建具有指定 MIME 类型和状态的文件夹具，用于检验媒体文件可用性。
        insertFile(PDF_FILE_ID, "manual.pdf", "application/pdf", "ACTIVE");
        // 创建具有指定 MIME 类型和状态的文件夹具，用于检验媒体文件可用性。
        insertFile(INACTIVE_FILE_ID, "inactive.png", "image/png", "FAILED");
        // 向隔离测试数据库写入商品媒体关联夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order, alt_text)
                VALUES (?, ?, ?, 'IMAGE', 1, 0, 'Current cover')
                """, MAIN_MEDIA_ID, PRODUCT_ID, MAIN_FILE_ID);
    }

    // 创建具有指定 MIME 类型和状态的文件夹具，用于检验媒体文件可用性。
    private void insertFile(long id, String name, String contentType, String status) {
        // 向隔离测试数据库写入文件对象夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES (?, 'smart-mall-media-test', ?, ?, ?, 128,
                        UNHEX(SHA2(?, 256)), 'PRODUCT_MEDIA', ?, ?)
                """, id, "products/" + name, name, contentType, name, status, OPERATOR_ID);
    }

    // 增加第二个媒体关联，以验证主图切换、替换和删除后的剩余数据。
    private void insertSecondAssociation() {
        // 向隔离测试数据库写入商品媒体关联夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order, alt_text)
                VALUES (?, ?, ?, 'IMAGE', 0, 5, 'Second image')
                """, SECOND_MEDIA_ID, PRODUCT_ID, SECOND_FILE_ID);
    }

    // 清除本组媒体关联、文件和商品等夹具，避免唯一键和外键影响下个用例。
    private void deleteFixtures() {
        // 仅按本组测试条件清除商品媒体关联夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE product_id = ?", PRODUCT_ID);
        // 仅按本组测试条件清除文件对象夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id BETWEEN ? AND ?",
                MAIN_FILE_ID, INACTIVE_FILE_ID);
        // 仅按本组测试条件清除商品夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        // 仅按本组测试条件清除用户角色关联夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        // 仅按本组测试条件清除用户夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
        // 仅按本组测试条件清除分类夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
    }

    // 执行传入的计数 SQL，并将数据库记录数与预期值比较。
    private void assertCount(String sql, int expected, Object... args) {
        // 执行测试 SQL，构造本用例的数据库状态。
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, args);
        org.assertj.core.api.Assertions.assertThat(count).isEqualTo(expected);
    }

    // 将固定测试字符串按 UTF-8 编码后转成 Base64，满足测试配置的密钥格式要求。
    private static String base64(String value) {
        // 返回固定输入的 UTF-8 Base64 编码，用于测试配置。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
