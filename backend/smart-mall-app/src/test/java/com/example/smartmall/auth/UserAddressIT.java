// 声明用户收货地址所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 delete：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
// 引入 get：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 引入 patch：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
// 引入 post：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
// 引入 header：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
// 引入 jsonPath：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 status：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入 AccessTokenIssuer：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AccessTokenIssuer;
// 引入 SensitiveValueHasher：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveValueHasher;
// 引入 JwtTestKeys：相关业务模块提供的类型或工具。
import com.example.smartmall.test.JwtTestKeys;
// 引入 JsonNode：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 ObjectMapper：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 StandardCharsets：处理 UTF-8 文本、二进制缓冲区或临时导出文件。
import java.nio.charset.StandardCharsets;
// 引入 Base64：使用集合、可选值、编码及文本工具。
import java.util.Base64;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 CyclicBarrier：控制测试中的并发状态或原子标记。
import java.util.concurrent.CyclicBarrier;
// 引入 ExecutorService：控制测试中的并发状态或原子标记。
import java.util.concurrent.ExecutorService;
// 引入 Executors：控制测试中的并发状态或原子标记。
import java.util.concurrent.Executors;
// 引入 Future：控制测试中的并发状态或原子标记。
import java.util.concurrent.Future;
// 引入 AfterEach：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.AfterEach;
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
// 引入 StringRedisTemplate：访问 Redis 缓存或执行原子脚本。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 HttpHeaders：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.HttpHeaders;
// 引入 MediaType：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.MediaType;
// 引入 JdbcTemplate：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 DynamicPropertyRegistry：构造 Spring 测试上下文或模拟 HTTP 请求。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入 DynamicPropertySource：构造 Spring 测试上下文或模拟 HTTP 请求。
import org.springframework.test.context.DynamicPropertySource;
// 引入 MockMvc：构造 Spring 测试上下文或模拟 HTTP 请求。
import org.springframework.test.web.servlet.MockMvc;
// 引入 MvcResult：构造 Spring 测试上下文或模拟 HTTP 请求。
import org.springframework.test.web.servlet.MvcResult;
// 引入 GenericContainer：声明集成测试依赖的容器设施。
import org.testcontainers.containers.GenericContainer;
// 引入 MySQLContainer：声明集成测试依赖的容器设施。
import org.testcontainers.containers.MySQLContainer;
// 引入 Container：声明集成测试依赖的容器设施。
import org.testcontainers.junit.jupiter.Container;
// 引入 Testcontainers：声明集成测试依赖的容器设施。
import org.testcontainers.junit.jupiter.Testcontainers;
// 引入 DockerImageName：声明集成测试依赖的容器设施。
import org.testcontainers.utility.DockerImageName;

// 将下方场景注册为自动化测试。
@SpringBootTest
// 通过该注解声明框架绑定、测试配置或映射规则。
@AutoConfigureMockMvc
// 为集成测试管理外部依赖容器的生命周期。
@Testcontainers
// 覆盖用户收货地址的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class UserAddressIT {

    // 约定 OWNER_ID：用户收货地址使用的固定参数，集中约束 OWNER_ID 的取值。
    private static final long OWNER_ID = 9_200_000_000_000_001L;
    // 约定 OTHER_OWNER_ID：用户收货地址使用的固定参数，集中约束 OTHER_OWNER_ID 的取值。
    private static final long OTHER_OWNER_ID = 9_200_000_000_000_002L;
    // 约定 ADMIN_ID：用户收货地址使用的固定参数，集中约束 ADMIN_ID 的取值。
    private static final long ADMIN_ID = 9_200_000_000_000_003L;
    // 约定 CUSTOMER_ROLE_ID：用户收货地址使用的固定参数，集中约束 CUSTOMER_ROLE_ID 的取值。
    private static final long CUSTOMER_ROLE_ID = 1L;
    // 约定 PLATFORM_ADMIN_ROLE_ID：用户收货地址使用的固定参数，集中约束 PLATFORM_ADMIN_ROLE_ID 的取值。
    private static final long PLATFORM_ADMIN_ROLE_ID = 5L;
    // 约定 ENCRYPTION_KEY：用户收货地址使用的固定参数，集中约束 ENCRYPTION_KEY 的取值。
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    // 约定 HMAC_KEY：用户收货地址使用的固定参数，集中约束 HMAC_KEY 的取值。
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");
    // 查询当前业务数据。
    private static final String CREATE_ADDRESS = """
            {
              "receiver":"张三",
              "phone":"13800138000",
              "provinceCode":"110000",
              "cityCode":"110100",
              "districtCode":"110105",
              "detail":"建国路88号测试大厦",
              "addressLabel":"家",
              "isDefault":%s
            }
            """;
    // 查询当前业务数据。
    private static final String UPDATE_ADDRESS = """
            {
              "receiver":"李四",
              "phone":"13900139000",
              "provinceCode":"310000",
              "cityCode":"310100",
              "districtCode":"310115",
              "detail":"世纪大道100号更新地址",
              "addressLabel":"公司"
            }
            """;

    // 声明测试所使用的容器依赖。
    @Container
    // 约定 MYSQL：复用本业务的基础查询或授权 SQL 片段。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 传入DockerImageName经 parse 处理得到的业务值，对应上方调用或结果构造中的参数。
            DockerImageName.parse("mysql:8.0.36"))
            // 指定当前集成测试独立使用的数据库名。
            .withDatabaseName("smart_mall_address_it")
            // 设置仅用于测试容器的合成数据库用户名。
            .withUsername("smart_mall_test")
            // 设置仅用于测试容器的合成数据库密码。
            .withPassword("smart_mall_test_password")
            // 为当前测试容器配置启动参数。
            .withCommand("--log-bin-trust-function-creators=1");

    // 声明测试所使用的容器依赖。
    @Container
    // 约定 REDIS：用户收货地址使用的固定参数，集中约束 REDIS 的取值。
    private static final GenericContainer<?> REDIS = new GenericContainer<>(
            // 传入按当前业务参数计算或拼接得到的值，对应上方调用或结果构造中的参数。
            DockerImageName.parse("redis:7.2.14-alpine"))
            // 声明测试 Redis 容器对外映射的端口。
            .withExposedPorts(6379);

    // 通过该注解声明框架绑定、测试配置或映射规则。
    @DynamicPropertySource
    // 向 Spring 测试上下文提供容器连接和合成安全配置。
    static void registerProperties(DynamicPropertyRegistry registry) {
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
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("smart-mall.security.cors.allowed-origins[0]", () -> "http://localhost:5173");
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("springdoc.api-docs.enabled", () -> "false");
    }

    // 由 Spring 注入构造器或测试需要的依赖实例。
    @Autowired
    // 声明模拟 HTTP 请求入口，用于当前请求、记录组件或方法参数传递。
    private MockMvc mockMvc;

    // 由 Spring 注入构造器或测试需要的依赖实例。
    @Autowired
    // 声明JDBC 数据库访问器，用于当前请求、记录组件或方法参数传递。
    private JdbcTemplate jdbcTemplate;

    // 由 Spring 注入构造器或测试需要的依赖实例。
    @Autowired
    // 声明Redis 字符串访问器，用于当前请求、记录组件或方法参数传递。
    private StringRedisTemplate redisTemplate;

    // 由 Spring 注入构造器或测试需要的依赖实例。
    @Autowired
    // 声明访问令牌签发器，用于当前请求、记录组件或方法参数传递。
    private AccessTokenIssuer accessTokenIssuer;

    // 由 Spring 注入构造器或测试需要的依赖实例。
    @Autowired
    // 声明敏感值摘要组件，用于当前请求、记录组件或方法参数传递。
    private SensitiveValueHasher valueHasher;

    // 由 Spring 注入构造器或测试需要的依赖实例。
    @Autowired
    // 声明JSON 编解码器，用于当前请求、记录组件或方法参数传递。
    private ObjectMapper objectMapper;

    // 每个用例运行前准备独立的测试前置条件。
    @BeforeEach
    // resetState。
    void resetState() {
        // 执行参数化数据库查询，并按下方映射函数读取结果。
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS test_reject_default_address");
        // 清除本集成测试的权限缓存，避免前一场景影响当前授权。
        clearRbacCache();
        // 按测试预留 ID 清理前次创建的夹具数据。
        deleteTestData();
        // 向测试数据库插入合成用户，并配置测试所需角色关系。
        createUser(OWNER_ID, "address_owner");
        // 向测试数据库插入合成用户，并配置测试所需角色关系。
        createUser(OTHER_OWNER_ID, "address_other");
        // 向测试数据库插入合成用户，并配置测试所需角色关系。
        createUser(ADMIN_ID, "address_admin");
        // 建立新用户与默认角色的关联。
        assignRole(OWNER_ID, CUSTOMER_ROLE_ID);
        // 建立新用户与默认角色的关联。
        assignRole(OTHER_OWNER_ID, CUSTOMER_ROLE_ID);
        // 建立新用户与默认角色的关联。
        assignRole(ADMIN_ID, PLATFORM_ADMIN_ROLE_ID);
    }

    // 通过该注解声明框架绑定、测试配置或映射规则。
    @AfterEach
    // cleanFailureTrigger。
    void cleanFailureTrigger() {
        // 执行参数化数据库查询，并按下方映射函数读取结果。
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS test_reject_default_address");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证密文内容或用途被篡改时认证校验失败，不返回明文。
    void addressEndpointsRequireAuthenticationAndCustomerRole() throws Exception {
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(get("/api/v1/users/me/addresses"))
                // 断言 HTTP 状态为 401 未认证。
                .andExpect(status().isUnauthorized())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-004"));

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(get("/api/v1/users/me/addresses")
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(ADMIN_ID, "address_admin"))))
                // 断言 HTTP 状态为 403 权限不足。
                .andExpect(status().isForbidden())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 createsFirstAddressAsDefaultAndStoresOnlyProtectedPii：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void createsFirstAddressAsDefaultAndStoresOnlyProtectedPii() throws Exception {
        // 取得模拟 HTTP 请求入口经 perform 处理得到的业务值，保存为本次处理结果供后续使用。
        MvcResult result = mockMvc.perform(postAddress(OWNER_ID, false))
                // 断言 HTTP 状态为 201 创建成功。
                .andExpect(status().isCreated())
                // 核对响应头或响应内容符合本场景的公开协议。
                .andExpect(header().string(HttpHeaders.LOCATION,
                        // 传入按当前业务参数计算或拼接得到的值，对应上方调用或结果构造中的参数。
                        org.hamcrest.Matchers.matchesPattern("/api/v1/users/me/addresses/[0-9]+")))
                // 核对响应 JSON 字段 $.data.receiverMasked符合本场景的公开协议。
                .andExpect(jsonPath("$.data.receiverMasked").value("张*"))
                // 核对响应 JSON 字段 $.data.phoneMasked符合本场景的公开协议。
                .andExpect(jsonPath("$.data.phoneMasked").value("138****8000"))
                // 核对响应 JSON 字段 $.data.detailMasked符合本场景的公开协议。
                .andExpect(jsonPath("$.data.detailMasked").value("建国路***"))
                // 核对响应 JSON 字段 $.data.isDefault符合本场景的公开协议。
                .andExpect(jsonPath("$.data.isDefault").value(true))
                // 取得模拟请求响应，供后续提取资源 ID、令牌或检查响应内容。
                .andReturn();
        // 取得当前表达式确定的业务值，保存为地址 ID供后续使用。
        long addressId = addressId(result);

        // 查询用户地址；动态值通过参数绑定传入。
        var stored = jdbcTemplate.queryForMap("""
                SELECT receiver_cipher, phone_cipher, phone_hash, detail_cipher, is_default
                FROM sys_user_address WHERE id = ?
                """, addressId);
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat((byte[]) stored.get("receiver_cipher"))
                // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
                .asString(StandardCharsets.UTF_8).doesNotContain("张三");
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat((byte[]) stored.get("phone_cipher"))
                // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
                .asString(StandardCharsets.UTF_8).doesNotContain("13800138000");
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat((byte[]) stored.get("detail_cipher"))
                // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
                .asString(StandardCharsets.UTF_8).doesNotContain("建国路88号测试大厦");
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat((byte[]) stored.get("phone_hash"))
                // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
                .containsExactly(valueHasher.hash("13800138000"));
        // 断言实际值等于预期 Boolean.TRUE，核对当前场景的业务结果。
        assertThat(stored.get("is_default")).isEqualTo(Boolean.TRUE);
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(result.getResponse().getContentAsString())
                // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
                .doesNotContain("张三", "13800138000", "建国路88号测试大厦");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 listsUpdatesAndSoftDeletesOnlyCurrentUsersAddresses：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void listsUpdatesAndSoftDeletesOnlyCurrentUsersAddresses() throws Exception {
        // 取得当前表达式确定的业务值，保存为ownerAddress供后续使用。
        long ownerAddress = createAddress(OWNER_ID, false);
        // 取得当前表达式确定的业务值，保存为otherAddress供后续使用。
        long otherAddress = createAddress(OTHER_OWNER_ID, false);

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(get("/api/v1/users/me/addresses")
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(OWNER_ID, "address_owner"))))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.length()符合本场景的公开协议。
                .andExpect(jsonPath("$.data.length()").value(1))
                // 核对响应 JSON 字段 $.data[0].id符合本场景的公开协议。
                .andExpect(jsonPath("$.data[0].id").value(Long.toString(ownerAddress)));

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(patch("/api/v1/users/me/addresses/{addressId}", ownerAddress)
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(OWNER_ID, "address_owner")))
                        // 声明响应内容类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 将本场景 JSON 数据写入 HTTP 请求体。
                        .content(UPDATE_ADDRESS))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.receiverMasked符合本场景的公开协议。
                .andExpect(jsonPath("$.data.receiverMasked").value("李*"))
                // 核对响应 JSON 字段 $.data.phoneMasked符合本场景的公开协议。
                .andExpect(jsonPath("$.data.phoneMasked").value("139****9000"))
                // 核对响应 JSON 字段 $.data.addressLabel符合本场景的公开协议。
                .andExpect(jsonPath("$.data.addressLabel").value("公司"));

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(delete("/api/v1/users/me/addresses/{addressId}", otherAddress)
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(OWNER_ID, "address_owner"))))
                // 核对响应头或响应内容符合本场景的公开协议。
                .andExpect(status().isNotFound())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-005"));

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(delete("/api/v1/users/me/addresses/{addressId}", ownerAddress)
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(OWNER_ID, "address_owner"))))
                // 断言 HTTP 状态为 204 无响应体成功。
                .andExpect(status().isNoContent());

        // 查询用户地址；动态值通过参数绑定传入。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_user_address
                WHERE id = ? AND deleted_at IS NOT NULL AND is_default = 0
                """, Integer.class, ownerAddress)).isEqualTo(1);
        // 查询用户地址；动态值通过参数绑定传入。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_user_address
                WHERE id = ? AND deleted_at IS NULL
                """, Integer.class, otherAddress)).isEqualTo(1);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 hidesOtherOwnersAddressAcrossMutationEndpoints：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void hidesOtherOwnersAddressAcrossMutationEndpoints() throws Exception {
        // 取得当前表达式确定的业务值，保存为otherAddress供后续使用。
        long otherAddress = createAddress(OTHER_OWNER_ID, false);
        // 取得当前表达式确定的业务值，保存为ownerToken供后续使用。
        String ownerToken = bearer(token(OWNER_ID, "address_owner"));

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(patch("/api/v1/users/me/addresses/{addressId}", otherAddress)
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, ownerToken)
                        // 声明响应内容类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 将本场景 JSON 数据写入 HTTP 请求体。
                        .content(UPDATE_ADDRESS))
                // 核对响应头或响应内容符合本场景的公开协议。
                .andExpect(status().isNotFound())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-005"));
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(patch("/api/v1/users/me/addresses/{addressId}/default", otherAddress)
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, ownerToken))
                // 核对响应头或响应内容符合本场景的公开协议。
                .andExpect(status().isNotFound())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-005"));
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(delete("/api/v1/users/me/addresses/{addressId}", otherAddress)
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, ownerToken))
                // 核对响应头或响应内容符合本场景的公开协议。
                .andExpect(status().isNotFound())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-005"));
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 switchesDefaultAndPromotesRemainingAddressWhenDefaultIsDeleted：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void switchesDefaultAndPromotesRemainingAddressWhenDefaultIsDeleted() throws Exception {
        // 取得当前表达式确定的业务值，保存为首次观察到的检索配置供后续使用。
        long first = createAddress(OWNER_ID, false);
        // 取得当前表达式确定的业务值，保存为second供后续使用。
        long second = createAddress(OWNER_ID, false);

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(patch("/api/v1/users/me/addresses/{addressId}/default", second)
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(OWNER_ID, "address_owner"))))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.isDefault符合本场景的公开协议。
                .andExpect(jsonPath("$.data.isDefault").value(true));
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(defaultAddressIds(OWNER_ID)).containsExactly(second);

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(delete("/api/v1/users/me/addresses/{addressId}", second)
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(OWNER_ID, "address_owner"))))
                // 断言 HTTP 状态为 204 无响应体成功。
                .andExpect(status().isNoContent());

        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(defaultAddressIds(OWNER_ID)).containsExactly(first);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 concurrentDefaultChangesRemainSerializedAndUnique：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void concurrentDefaultChangesRemainSerializedAndUnique() throws Exception {
        // 传入当前表达式确定的业务值，对应上方调用或结果构造中的参数。
        createAddress(OWNER_ID, false);
        // 取得当前表达式确定的业务值，保存为second供后续使用。
        long second = createAddress(OWNER_ID, false);
        // 取得当前表达式确定的业务值，保存为third供后续使用。
        long third = createAddress(OWNER_ID, false);
        // 取得当前表达式确定的业务值，保存为ownerToken供后续使用。
        String ownerToken = bearer(token(OWNER_ID, "address_owner"));
        // 取得CyclicBarrier对象，保存为已解析的起始时间供后续使用。
        CyclicBarrier start = new CyclicBarrier(2);
        // 取得Executors经 newFixedThreadPool 处理得到的业务值，保存为executor供后续使用。
        ExecutorService executor = Executors.newFixedThreadPool(2);
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得按当前业务参数计算或拼接得到的值，保存为setSecond供后续使用。
            Future<Integer> setSecond = executor.submit(() -> {
                // 传入已解析的起始时间中的await，对应上方调用或结果构造中的参数。
                start.await();
                // 返回当前表达式确定的业务值。
                return responseStatus(patch(
                        // 传入约定的文本或状态常量、second，按上方方法或记录构造器的参数顺序绑定。
                        "/api/v1/users/me/addresses/{addressId}/default", second)
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, ownerToken));
            });
            // 取得按当前业务参数计算或拼接得到的值，保存为setThird供后续使用。
            Future<Integer> setThird = executor.submit(() -> {
                // 传入已解析的起始时间中的await，对应上方调用或结果构造中的参数。
                start.await();
                // 返回当前表达式确定的业务值。
                return responseStatus(patch(
                        // 传入约定的文本或状态常量、third，按上方方法或记录构造器的参数顺序绑定。
                        "/api/v1/users/me/addresses/{addressId}/default", third)
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, ownerToken));
            });

            // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
            assertThat(List.of(setSecond.get(), setThird.get())).containsOnly(200);
        // 无论成功失败都释放本次处理持有的临时资源。
        } finally {
            // 传入executor中的shutdownNow，对应上方调用或结果构造中的参数。
            executor.shutdownNow();
        }

        // 断言集合条数符合当前分页、历史或过滤场景。
        assertThat(defaultAddressIds(OWNER_ID)).hasSize(1);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 failedDefaultWriteRollsBackClearedDefault：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void failedDefaultWriteRollsBackClearedDefault() throws Exception {
        // 取得当前表达式确定的业务值，保存为首次观察到的检索配置供后续使用。
        long first = createAddress(OWNER_ID, false);
        // 取得当前表达式确定的业务值，保存为second供后续使用。
        long second = createAddress(OWNER_ID, false);
        // 按条件更新on。
        jdbcTemplate.execute("""
                CREATE TRIGGER test_reject_default_address
                BEFORE UPDATE ON sys_user_address
                FOR EACH ROW
                BEGIN
                  IF NEW.id = %d AND NEW.is_default = 1 THEN
                    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test default failure';
                  END IF;
                END
                """.formatted(second));

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(patch("/api/v1/users/me/addresses/{addressId}/default", second)
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(OWNER_ID, "address_owner"))))
                // 断言 HTTP 状态为 503 依赖不可用。
                .andExpect(status().isServiceUnavailable())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-009"));

        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(defaultAddressIds(OWNER_ID)).containsExactly(first);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void rejectsInvalidAddressInputBeforeWriting() throws Exception {
        // 取得CREATE_ADDRESS经 formatted 处理得到的业务值，保存为invalid供后续使用。
        String invalid = CREATE_ADDRESS.formatted(false).replace("13800138000", "1380000");

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(post("/api/v1/users/me/addresses")
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(OWNER_ID, "address_owner")))
                        // 声明响应内容类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 将本场景 JSON 数据写入 HTTP 请求体。
                        .content(invalid))
                // 断言 HTTP 状态为 400 参数错误。
                .andExpect(status().isBadRequest())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-001"))
                // 核对响应 JSON 字段 $.fieldErrors[0].field符合本场景的公开协议。
                .andExpect(jsonPath("$.fieldErrors[0].field").value("phone"));

        // 查询用户地址；动态值通过参数绑定传入。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_user_address WHERE user_id = ?
                """, Integer.class, OWNER_ID)).isZero();
    }

    // postAddress。
    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder postAddress(
            // 接收用户 ID，供本方法或记录组件使用。
            long userId,
            // 接收是否默认地址，供本方法或记录组件使用。
            boolean defaultAddress) {
        // 取得根据当前数据与业务边界比较所得的判定选择约定的文本或状态常量或约定的文本或状态常量，保存为规范化用户名供后续使用。
        String username = userId == OWNER_ID ? "address_owner" : "address_other";
        // 返回按当前业务参数计算或拼接得到的值。
        return post("/api/v1/users/me/addresses")
                // 写入响应头。
                .header(HttpHeaders.AUTHORIZATION, bearer(token(userId, username)))
                // 声明响应内容类型。
                .contentType(MediaType.APPLICATION_JSON)
                // 将本场景 JSON 数据写入 HTTP 请求体。
                .content(CREATE_ADDRESS.formatted(defaultAddress));
    }

    // 创建收货地址记录。
    private long createAddress(long userId, boolean defaultAddress) throws Exception {
        // 返回模拟 HTTP 请求入口经 perform 处理得到的业务值。
        return addressId(mockMvc.perform(postAddress(userId, defaultAddress))
                // 断言 HTTP 状态为 201 创建成功。
                .andExpect(status().isCreated())
                // 取得模拟请求响应，供后续提取资源 ID、令牌或检查响应内容。
                .andReturn());
    }

    // addressId。
    private long addressId(MvcResult result) throws Exception {
        // 取得JSON 文本解析出的树节点，保存为body供后续使用。
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsByteArray());
        // 返回Long经 parseUnsignedLong 处理得到的业务值。
        return Long.parseUnsignedLong(body.path("data").path("id").asText());
    }

    // responseStatus。
    private int responseStatus(
            // 声明接口请求数据，用于当前请求、记录组件或方法参数传递。
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request)
            // 声明底层数据库或密码学操作可能抛出的受检异常，交由调用方捕获处理。
            throws Exception {
        // 返回模拟 HTTP 请求入口经 perform 处理得到的业务值。
        return mockMvc.perform(request).andReturn().getResponse().getStatus();
    }

    // 签发指定测试用户的合成访问令牌。
    private String token(long userId, String username) {
        // 返回访问令牌签发器经 issue 处理得到的业务值。
        return accessTokenIssuer.issue(userId, username, List.of("JWT_CLAIM_IS_NOT_AUTHORITY")).value();
    }

    // bearer。
    private String bearer(String token) {
        // 返回约定的文本或状态常量。
        return "Bearer " + token;
    }

    // 向测试数据库插入合成用户，并配置测试所需角色关系。
    private void createUser(long userId, String username) {
        // 向用户写入记录；动态值通过参数绑定传入。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, '$2a$12$test-only-unused-hash', ?, 'ACTIVE')
                """, userId, username, username);
    }

    // 建立新用户与默认角色的关联。
    private void assignRole(long userId, long roleId) {
        // 向用户角色关联写入记录；动态值通过参数绑定传入。
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id, assigned_by)
                VALUES (?, ?, NULL)
                """, userId, roleId);
    }

    // defaultAddressIds。
    private List<Long> defaultAddressIds(long userId) {
        // 查询用户地址；动态值通过参数绑定传入。
        return jdbcTemplate.queryForList("""
                SELECT id FROM sys_user_address
                WHERE user_id = ? AND is_default = 1 AND deleted_at IS NULL
                """, Long.class, userId);
    }

    // 清除本集成测试的权限缓存，避免前一场景影响当前授权。
    private void clearRbacCache() {
        // 取得按当前业务参数计算或拼接得到的值，保存为keys供后续使用。
        Set<String> keys = redisTemplate.keys("smart-mall:rbac:*");
        // 若keys有值并满足额外约束，进入此分支处理。
        if (keys != null && !keys.isEmpty()) {
            // 删除本次用户或测试范围内的 Redis 键，使旧权限快照或夹具缓存失效。
            redisTemplate.delete(keys);
        }
    }

    // 按测试预留 ID 清理前次创建的夹具数据。
    private void deleteTestData() {
        // 逐项处理List经 of 处理得到的业务值，使每条记录遵循相同业务规则。
        for (long userId : List.of(OWNER_ID, OTHER_OWNER_ID, ADMIN_ID)) {
            // 按条件删除用户地址关联记录；动态值通过参数绑定传入。
            jdbcTemplate.update("DELETE FROM sys_user_address WHERE user_id = ?", userId);
            // 按条件删除用户角色关联关联记录；动态值通过参数绑定传入。
            jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", userId);
            // 按条件删除用户关联记录；动态值通过参数绑定传入。
            jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", userId);
        }
    }

    // base64。
    private static String base64(String value) {
        // 返回UTF-8 编码的文本字节。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
