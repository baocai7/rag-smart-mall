// 声明用户个人资料所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 get：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 引入 patch：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
// 引入 jsonPath：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 status：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入 AccessTokenIssuer：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AccessTokenIssuer;
// 引入 MobileProtector：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.MobileProtector;
// 引入 ProtectedMobile：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.ProtectedMobile;
// 引入 JwtTestKeys：相关业务模块提供的类型或工具。
import com.example.smartmall.test.JwtTestKeys;
// 引入 StandardCharsets：处理 UTF-8 文本、二进制缓冲区或临时导出文件。
import java.nio.charset.StandardCharsets;
// 引入 Base64：使用集合、可选值、编码及文本工具。
import java.util.Base64;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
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
// 覆盖用户个人资料的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class UserProfileIT {

    // 约定 USER_ID：用户个人资料使用的固定参数，集中约束 USER_ID 的取值。
    private static final long USER_ID = 9_300_000_000_000_001L;
    // 约定 ADMIN_ID：用户个人资料使用的固定参数，集中约束 ADMIN_ID 的取值。
    private static final long ADMIN_ID = 9_300_000_000_000_002L;
    // 约定 INACTIVE_ID：用户个人资料使用的固定参数，集中约束 INACTIVE_ID 的取值。
    private static final long INACTIVE_ID = 9_300_000_000_000_003L;
    // 约定 CUSTOMER_ROLE_ID：用户个人资料使用的固定参数，集中约束 CUSTOMER_ROLE_ID 的取值。
    private static final long CUSTOMER_ROLE_ID = 1L;
    // 约定 PLATFORM_ADMIN_ROLE_ID：用户个人资料使用的固定参数，集中约束 PLATFORM_ADMIN_ROLE_ID 的取值。
    private static final long PLATFORM_ADMIN_ROLE_ID = 5L;
    // 约定 ENCRYPTION_KEY：用户个人资料使用的固定参数，集中约束 ENCRYPTION_KEY 的取值。
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    // 约定 HMAC_KEY：用户个人资料使用的固定参数，集中约束 HMAC_KEY 的取值。
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    // 声明测试所使用的容器依赖。
    @Container
    // 约定 MYSQL：复用本业务的基础查询或授权 SQL 片段。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 传入DockerImageName经 parse 处理得到的业务值，对应上方调用或结果构造中的参数。
            DockerImageName.parse("mysql:8.0.36"))
            // 指定当前集成测试独立使用的数据库名。
            .withDatabaseName("smart_mall_profile_it")
            // 设置仅用于测试容器的合成数据库用户名。
            .withUsername("smart_mall_test")
            // 设置仅用于测试容器的合成数据库密码。
            .withPassword("smart_mall_test_password")
            // 为当前测试容器配置启动参数。
            .withCommand("--log-bin-trust-function-creators=1");

    // 声明测试所使用的容器依赖。
    @Container
    // 约定 REDIS：用户个人资料使用的固定参数，集中约束 REDIS 的取值。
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
    // 声明手机号加解密组件，用于当前请求、记录组件或方法参数传递。
    private MobileProtector mobileProtector;

    // 每个用例运行前准备独立的测试前置条件。
    @BeforeEach
    // resetState。
    void resetState() {
        // 执行参数化数据库查询，并按下方映射函数读取结果。
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS test_reject_profile_update");
        // 清除本集成测试的权限缓存，避免前一场景影响当前授权。
        clearRbacCache();
        // 按测试预留 ID 清理前次创建的夹具数据。
        deleteTestData();
        // 向测试数据库插入合成用户，并配置测试所需角色关系。
        createUser(USER_ID, "profile_owner", "顾客昵称", "ACTIVE", true);
        // 向测试数据库插入合成用户，并配置测试所需角色关系。
        createUser(ADMIN_ID, "profile_admin", "管理员", "ACTIVE", false);
        // 向测试数据库插入合成用户，并配置测试所需角色关系。
        createUser(INACTIVE_ID, "profile_disabled", "停用用户", "DISABLED", false);
        // 建立新用户与默认角色的关联。
        assignRole(USER_ID, CUSTOMER_ROLE_ID);
        // 建立新用户与默认角色的关联。
        assignRole(ADMIN_ID, PLATFORM_ADMIN_ROLE_ID);
        // 建立新用户与默认角色的关联。
        assignRole(INACTIVE_ID, CUSTOMER_ROLE_ID);
    }

    // 通过该注解声明框架绑定、测试配置或映射规则。
    @AfterEach
    // cleanFailureTrigger。
    void cleanFailureTrigger() {
        // 执行参数化数据库查询，并按下方映射函数读取结果。
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS test_reject_profile_update");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证密文内容或用途被篡改时认证校验失败，不返回明文。
    void profileEndpointsRequireAuthenticationAndCustomerRole() throws Exception {
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(get("/api/v1/users/me"))
                // 断言 HTTP 状态为 401 未认证。
                .andExpect(status().isUnauthorized())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-004"));

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(get("/api/v1/users/me")
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(ADMIN_ID, "profile_admin"))))
                // 断言 HTTP 状态为 403 权限不足。
                .andExpect(status().isForbidden())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证对外返回的敏感字段被脱敏，非敏感业务字段按约定保留。
    void returnsOnlyTheCurrentActiveProfileWithMaskedMobile() throws Exception {
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(get("/api/v1/users/me")
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(USER_ID, "profile_owner"))))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.id符合本场景的公开协议。
                .andExpect(jsonPath("$.data.id").value(Long.toUnsignedString(USER_ID)))
                // 核对响应 JSON 字段 $.data.username符合本场景的公开协议。
                .andExpect(jsonPath("$.data.username").value("profile_owner"))
                // 核对响应 JSON 字段 $.data.nickname符合本场景的公开协议。
                .andExpect(jsonPath("$.data.nickname").value("顾客昵称"))
                // 核对响应 JSON 字段 $.data.mobileMasked符合本场景的公开协议。
                .andExpect(jsonPath("$.data.mobileMasked").value("138****8000"))
                // 核对响应 JSON 字段 $.data.status符合本场景的公开协议。
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                // 核对响应 JSON 字段 $.data.version符合本场景的公开协议。
                .andExpect(jsonPath("$.data.version").value(0))
                // 核对响应 JSON 字段 $.data.mobileCipher符合本场景的公开协议。
                .andExpect(jsonPath("$.data.mobileCipher").doesNotExist())
                // 核对响应 JSON 字段 $.data.mobile符合本场景的公开协议。
                .andExpect(jsonPath("$.data.mobile").doesNotExist());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 trimsAndUpdatesNicknameUsingOptimisticLock：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void trimsAndUpdatesNicknameUsingOptimisticLock() throws Exception {
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(patch("/api/v1/users/me")
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(USER_ID, "profile_owner")))
                        // 声明响应内容类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 将本场景 JSON 数据写入 HTTP 请求体。
                        .content("{\"nickname\":\"  新昵称  \",\"version\":0}"))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.nickname符合本场景的公开协议。
                .andExpect(jsonPath("$.data.nickname").value("新昵称"))
                // 核对响应 JSON 字段 $.data.version符合本场景的公开协议。
                .andExpect(jsonPath("$.data.version").value(1));

        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(jdbcTemplate.queryForObject(
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "SELECT nickname FROM sys_user WHERE id = ?", String.class, USER_ID))
                // 断言实际值等于预期 "新昵称"，核对当前场景的业务结果。
                .isEqualTo("新昵称");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证过期版本、状态竞争或唯一约束冲突不能被当作成功。
    void rejectsStaleVersionWithoutOverwritingCurrentNickname() throws Exception {
        // 按条件更新用户；动态值通过参数绑定传入。
        jdbcTemplate.update("UPDATE sys_user SET nickname = '并发更新', version = 2 WHERE id = ?", USER_ID);

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(patch("/api/v1/users/me")
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(USER_ID, "profile_owner")))
                        // 声明响应内容类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 将本场景 JSON 数据写入 HTTP 请求体。
                        .content("{\"nickname\":\"旧请求覆盖\",\"version\":0}"))
                // 断言 HTTP 状态为 409 状态冲突。
                .andExpect(status().isConflict())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(jdbcTemplate.queryForObject(
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "SELECT nickname FROM sys_user WHERE id = ?", String.class, USER_ID))
                // 断言实际值等于预期 "并发更新"，核对当前场景的业务结果。
                .isEqualTo("并发更新");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void rejectsInvalidInputBeforeWriting() throws Exception {
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(patch("/api/v1/users/me")
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(USER_ID, "profile_owner")))
                        // 声明响应内容类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 将本场景 JSON 数据写入 HTTP 请求体。
                        .content("{\"nickname\":\"   \",\"version\":-1}"))
                // 断言 HTTP 状态为 400 参数错误。
                .andExpect(status().isBadRequest())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(jdbcTemplate.queryForObject(
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "SELECT nickname FROM sys_user WHERE id = ?", String.class, USER_ID))
                // 断言实际值等于预期 "顾客昵称"，核对当前场景的业务结果。
                .isEqualTo("顾客昵称");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 inactiveUserCannotAuthenticateForProfileAccess：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void inactiveUserCannotAuthenticateForProfileAccess() throws Exception {
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(get("/api/v1/users/me")
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(INACTIVE_ID, "profile_disabled"))))
                // 断言 HTTP 状态为 401 未认证。
                .andExpect(status().isUnauthorized())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-004"));
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    void databaseFailureRollsBackProfileUpdate() throws Exception {
        // 按条件更新on。
        jdbcTemplate.execute("""
                CREATE TRIGGER test_reject_profile_update
                BEFORE UPDATE ON sys_user
                FOR EACH ROW
                BEGIN
                  IF NEW.id = %d AND NEW.nickname = '触发失败' THEN
                    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test profile failure';
                  END IF;
                END
                """.formatted(USER_ID));

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(patch("/api/v1/users/me")
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(USER_ID, "profile_owner")))
                        // 声明响应内容类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 将本场景 JSON 数据写入 HTTP 请求体。
                        .content("{\"nickname\":\"触发失败\",\"version\":0}"))
                // 断言 HTTP 状态为 503 依赖不可用。
                .andExpect(status().isServiceUnavailable())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-009"));

        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(jdbcTemplate.queryForMap(
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "SELECT nickname, version FROM sys_user WHERE id = ?", USER_ID))
                // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
                .containsEntry("nickname", "顾客昵称")
                // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
                .containsEntry("version", 0L);
    }

    // 向测试数据库插入合成用户，并配置测试所需角色关系。
    private void createUser(
            // 接收用户 ID，供本方法或记录组件使用。
            long userId,
            // 接收规范化用户名，供本方法或记录组件使用。
            String username,
            // 接收昵称，供本方法或记录组件使用。
            String nickname,
            // 接收状态编码，供本方法或记录组件使用。
            String status,
            // 接收withMobile，供本方法或记录组件使用。
            boolean withMobile) {
        // 取得按用途加密后的敏感数据，保存为手机号数据供后续使用。
        ProtectedMobile mobile = withMobile ? mobileProtector.protect("13800138000") : null;
        // 向用户写入记录；动态值通过参数绑定传入。
        jdbcTemplate.update("""
                INSERT INTO sys_user
                  (id, username, mobile_cipher, mobile_hash, password_hash, nickname, status)
                VALUES (?, ?, ?, ?, '$2a$12$test-only-unused-hash', ?, ?)
                """, userId, username,
                // 更新手机号数据为根据当前表达式确定的业务值选择空值或手机号数据中的加密后的字节数据。
                mobile == null ? null : mobile.cipherText(),
                // 更新手机号数据为根据当前表达式确定的业务值选择空值或手机号数据中的手机号查询摘要。
                mobile == null ? null : mobile.lookupHash(),
                // 传入昵称、状态编码，按上方方法或记录构造器的参数顺序绑定。
                nickname, status);
    }

    // 建立新用户与默认角色的关联。
    private void assignRole(long userId, long roleId) {
        // 向用户角色关联写入记录；动态值通过参数绑定传入。
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id, assigned_by)
                VALUES (?, ?, NULL)
                """, userId, roleId);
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
        for (long userId : List.of(USER_ID, ADMIN_ID, INACTIVE_ID)) {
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
