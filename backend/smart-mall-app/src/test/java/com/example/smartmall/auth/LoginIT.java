// 声明登录请求所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 hasItem，用于本文件的类型声明与实现依赖。
import static org.hamcrest.Matchers.hasItem;
// 引入 not，用于本文件的类型声明与实现依赖。
import static org.hamcrest.Matchers.not;
// 引入 get：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 引入 post：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
// 引入 header：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
// 引入 jsonPath：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 status：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入 ApiHeaders：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiHeaders;
// 引入 RbacService：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.RbacService;
// 引入 JwtTestKeys：相关业务模块提供的类型或工具。
import com.example.smartmall.test.JwtTestKeys;
// 引入 JsonNode：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 ObjectMapper：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 Cookie：读取原始 HTTP 请求或写入响应。
import jakarta.servlet.http.Cookie;
// 引入 StandardCharsets：处理 UTF-8 文本、二进制缓冲区或临时导出文件。
import java.nio.charset.StandardCharsets;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 ZoneOffset：处理业务时间、时区及有效期。
import java.time.ZoneOffset;
// 引入 Base64：使用集合、可选值、编码及文本工具。
import java.util.Base64;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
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
// 引入 DockerClientFactory：声明集成测试依赖的容器设施。
import org.testcontainers.DockerClientFactory;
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
// 覆盖登录请求的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class LoginIT {

    // 约定 USERNAME：登录请求使用的固定参数，集中约束 USERNAME 的取值。
    private static final String USERNAME = "login_user";
    // 约定 PHONE：登录请求使用的固定参数，集中约束 PHONE 的取值。
    private static final String PHONE = "13600136000";
    // 约定 PASSWORD：登录请求使用的固定参数，集中约束 PASSWORD 的取值。
    private static final String PASSWORD = "correct-horse-battery-staple";
    // 约定 ORIGIN：登录请求使用的固定参数，集中约束 ORIGIN 的取值。
    private static final String ORIGIN = "http://localhost:5173";
    // 约定 REFRESH_COOKIE：登录请求使用的固定参数，集中约束 REFRESH_COOKIE 的取值。
    private static final String REFRESH_COOKIE = "smart_mall_refresh";
    // 约定 CSRF_COOKIE：登录请求使用的固定参数，集中约束 CSRF_COOKIE 的取值。
    private static final String CSRF_COOKIE = "smart_mall_csrf";
    // 约定 ENCRYPTION_KEY：登录请求使用的固定参数，集中约束 ENCRYPTION_KEY 的取值。
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    // 约定 HMAC_KEY：登录请求使用的固定参数，集中约束 HMAC_KEY 的取值。
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");
    // 约定 NO_ACCESS_ROLE_ID：登录请求使用的固定参数，集中约束 NO_ACCESS_ROLE_ID 的取值。
    private static final long NO_ACCESS_ROLE_ID = 9_000_000_000_000_001L;
    // 约定 NO_ACCESS_ROLE：登录请求使用的固定参数，集中约束 NO_ACCESS_ROLE 的取值。
    private static final String NO_ACCESS_ROLE = "LOGIN_TEST_NO_ACCESS";

    // 声明测试所使用的容器依赖。
    @Container
    // 约定 MYSQL：复用本业务的基础查询或授权 SQL 片段。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 传入DockerImageName经 parse 处理得到的业务值，对应上方调用或结果构造中的参数。
            DockerImageName.parse("mysql:8.0.36"))
            // 指定当前集成测试独立使用的数据库名。
            .withDatabaseName("smart_mall_login_it")
            // 设置仅用于测试容器的合成数据库用户名。
            .withUsername("smart_mall_test")
            // 设置仅用于测试容器的合成数据库密码。
            .withPassword("smart_mall_test_password");

    // 声明测试所使用的容器依赖。
    @Container
    // 约定 REDIS：登录请求使用的固定参数，集中约束 REDIS 的取值。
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
    // 声明JSON 编解码器，用于当前请求、记录组件或方法参数传递。
    private ObjectMapper objectMapper;

    // 由 Spring 注入构造器或测试需要的依赖实例。
    @Autowired
    // 声明角色权限缓存服务，用于当前请求、记录组件或方法参数传递。
    private RbacService rbacService;

    // 每个用例运行前准备独立的测试前置条件。
    @BeforeEach
    // resetState。
    void resetState() throws Exception {
        // 取得按当前业务参数计算或拼接得到的值，保存为rateKeys供后续使用。
        Set<String> rateKeys = redisTemplate.keys("smart-mall:rate:login:*");
        // 若rateKeys有值并满足额外约束，进入此分支处理。
        if (rateKeys != null && !rateKeys.isEmpty()) {
            // 删除本次用户或测试范围内的 Redis 键，使旧权限快照或夹具缓存失效。
            redisTemplate.delete(rateKeys);
        }
        // 取得按当前业务参数计算或拼接得到的值，保存为rbacKeys供后续使用。
        Set<String> rbacKeys = redisTemplate.keys("smart-mall:rbac:*");
        // 若rbacKeys有值并满足额外约束，进入此分支处理。
        if (rbacKeys != null && !rbacKeys.isEmpty()) {
            // 删除本次用户或测试范围内的 Redis 键，使旧权限快照或夹具缓存失效。
            redisTemplate.delete(rbacKeys);
        }
        // 查询用户角色关联、用户；动态值通过参数绑定传入。
        jdbcTemplate.update("""
                DELETE ur FROM sys_user_role ur
                JOIN sys_user u ON u.id = ur.user_id
                WHERE u.username = ?
                """, USERNAME);
        // 按条件删除用户关联记录；动态值通过参数绑定传入。
        jdbcTemplate.update("DELETE FROM sys_user WHERE username = ?", USERNAME);
        // 按条件删除角色关联记录；动态值通过参数绑定传入。
        jdbcTemplate.update("DELETE FROM sys_role WHERE role_code = ?", NO_ACCESS_ROLE);
        // 传入当前表达式确定的业务值，对应上方调用或结果构造中的参数。
        registerUser();
        // 按条件删除刷新会话、用户关联记录；动态值通过参数绑定传入。
        jdbcTemplate.update("""
                DELETE FROM sys_auth_session
                WHERE user_id = (SELECT id FROM sys_user WHERE username = ?)
                """, USERNAME);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 usernameAndPhoneLoginSucceedAndIssueDay13Tokens：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void usernameAndPhoneLoginSucceedAndIssueDay13Tokens() throws Exception {
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(login(USERNAME.toUpperCase(), PASSWORD))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("0"))
                // 核对响应 JSON 字段 $.data.user.username符合本场景的公开协议。
                .andExpect(jsonPath("$.data.user.username").value(USERNAME))
                // 核对响应 JSON 字段 $.data.user.roles[0]符合本场景的公开协议。
                .andExpect(jsonPath("$.data.user.roles[0]").value("CUSTOMER"))
                // 核对响应 JSON 字段 $.data.accessToken符合本场景的公开协议。
                .andExpect(jsonPath("$.data.accessToken").isString())
                // 核对响应 JSON 字段 $.data.tokenType符合本场景的公开协议。
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                // 核对响应 JSON 字段 $.data.expiresIn符合本场景的公开协议。
                .andExpect(jsonPath("$.data.expiresIn").isNumber())
                // 核对响应 JSON 字段 $.data.csrfToken符合本场景的公开协议。
                .andExpect(jsonPath("$.data.csrfToken").isString())
                // 核对响应头或响应内容符合本场景的公开协议。
                .andExpect(header().exists(HttpHeaders.SET_COOKIE));

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(login(PHONE, PASSWORD))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.user.username符合本场景的公开协议。
                .andExpect(jsonPath("$.data.user.username").value(USERNAME));

        // 查询用户；动态值通过参数绑定传入。
        var state = jdbcTemplate.queryForMap("""
                SELECT failed_login_count, failed_login_window_started_at, locked_until, last_login_at
                FROM sys_user WHERE username = ?
                """, USERNAME);
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(((Number) state.get("failed_login_count")).intValue()).isZero();
        // 断言可选字段保持为空，未泄露或生成不应出现的数据。
        assertThat(state.get("failed_login_window_started_at")).isNull();
        // 断言可选字段保持为空，未泄露或生成不应出现的数据。
        assertThat(state.get("locked_until")).isNull();
        // 断言所需结果或字段已生成。
        assertThat(state.get("last_login_at")).isNotNull();

        // 取得按当前业务参数计算或拼接得到的值，保存为rateKeys供后续使用。
        Set<String> rateKeys = redisTemplate.keys("smart-mall:rate:login:*");
        // 断言所需结果或字段已生成。
        assertThat(rateKeys).isNotNull().isNotEmpty();
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(rateKeys).allSatisfy(key -> assertThat(key)
                // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
                .doesNotContain(USERNAME, PHONE, "127.0.0.1"));
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 loginFailsClosedWithSanitized503WhenRedisRateLimiterIsUnavailable：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void loginFailsClosedWithSanitized503WhenRedisRateLimiterIsUnavailable() throws Exception {
        // 传入DockerClientFactory经 instance 处理得到的业务值，对应上方调用或结果构造中的参数。
        DockerClientFactory.instance().client().pauseContainerCmd(REDIS.getContainerId()).exec();
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
            mockMvc.perform(login(USERNAME, PASSWORD))
                    // 断言 HTTP 状态为 503 依赖不可用。
                    .andExpect(status().isServiceUnavailable())
                    // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                    .andExpect(jsonPath("$.code").value("ERR-009"))
                    // 核对响应 JSON 字段 $.message符合本场景的公开协议。
                    .andExpect(jsonPath("$.message").value(
                            // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                            "Authentication service is temporarily unavailable."));
        // 无论成功失败都释放本次处理持有的临时资源。
        } finally {
            // 传入DockerClientFactory经 instance 处理得到的业务值，对应上方调用或结果构造中的参数。
            DockerClientFactory.instance().client().unpauseContainerCmd(REDIS.getContainerId()).exec();
        }
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 unknownAccountAndWrongPasswordUseTheSameResponse：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void unknownAccountAndWrongPasswordUseTheSameResponse() throws Exception {
        // 取得按当前业务参数计算或拼接得到的值，保存为未知且未探测的模型状态供后续使用。
        MvcResult unknown = mockMvc.perform(login("unknown_account", "wrong-password"))
                // 断言 HTTP 状态为 401 未认证。
                .andExpect(status().isUnauthorized())
                // 取得模拟请求响应，供后续提取资源 ID、令牌或检查响应内容。
                .andReturn();
        // 取得按当前业务参数计算或拼接得到的值，保存为wrong供后续使用。
        MvcResult wrong = mockMvc.perform(login(USERNAME, "wrong-password"))
                // 断言 HTTP 状态为 401 未认证。
                .andExpect(status().isUnauthorized())
                // 取得模拟请求响应，供后续提取资源 ID、令牌或检查响应内容。
                .andReturn();

        // 断言实际值等于预期 errorSignature(wrong)，核对当前场景的业务结果。
        assertThat(errorSignature(unknown)).isEqualTo(errorSignature(wrong));
        // 断言实际值等于预期 "ERR-004|Account or password is incorrect."，核对当前场景的业务结果。
        assertThat(errorSignature(wrong)).isEqualTo("ERR-004|Account or password is incorrect.");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证按该业务的完整实时权限范围过滤结果并阻止越权访问。
    void fifthFailureLocksAccountAndCorrectPasswordRemainsGenericUnauthorized() throws Exception {
        // 逐项处理当前集合中的元素，使每条记录遵循相同业务规则。
        for (int attempt = 1; attempt <= 5; attempt++) {
            // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
            mockMvc.perform(login(USERNAME, "wrong-password-" + attempt))
                    // 断言 HTTP 状态为 401 未认证。
                    .andExpect(status().isUnauthorized())
                    // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                    .andExpect(jsonPath("$.code").value("ERR-004"));
        }

        // 查询用户；动态值通过参数绑定传入。
        var state = jdbcTemplate.queryForMap("""
                SELECT status, failed_login_count, failed_login_window_started_at, locked_until
                FROM sys_user WHERE username = ?
                """, USERNAME);
        // 断言实际值等于预期 "LOCKED"，核对当前场景的业务结果。
        assertThat(state.get("status")).isEqualTo("LOCKED");
        // 断言实际值等于预期 5，核对当前场景的业务结果。
        assertThat(((Number) state.get("failed_login_count")).intValue()).isEqualTo(5);
        // 断言所需结果或字段已生成。
        assertThat(state.get("failed_login_window_started_at")).isNotNull();
        // 断言所需结果或字段已生成。
        assertThat(state.get("locked_until")).isNotNull();

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(login(USERNAME, PASSWORD))
                // 断言 HTTP 状态为 401 未认证。
                .andExpect(status().isUnauthorized())
                // 核对响应 JSON 字段 $.message符合本场景的公开协议。
                .andExpect(jsonPath("$.message").value("Account or password is incorrect."));
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证有效身份与合法业务状态下流程成功，核对返回结果及持久化交互。
    void expiredFailureWindowStartsANewCounterAndSuccessClearsIt() throws Exception {
        // 按条件更新用户；动态值通过参数绑定传入。
        jdbcTemplate.update("""
                UPDATE sys_user
                SET failed_login_count = 4,
                    failed_login_window_started_at = ?,
                    status = 'ACTIVE',
                    locked_until = NULL
                WHERE username = ?
                """, LocalDateTime.now(ZoneOffset.UTC).minusMinutes(16), USERNAME);

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(login(USERNAME, "wrong-password"))
                // 断言 HTTP 状态为 401 未认证。
                .andExpect(status().isUnauthorized());
        // 取得JDBC 数据库访问器经 queryForObject 处理得到的业务值，保存为countAfterExpiredWindow供后续使用。
        Integer countAfterExpiredWindow = jdbcTemplate.queryForObject(
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "SELECT failed_login_count FROM sys_user WHERE username = ?",
                // 传入当前表达式确定的业务值，对应上方调用或结果构造中的参数。
                Integer.class,
                // 向上方调用传入USERNAME。
                USERNAME);
        // 断言实际值等于预期 1，核对当前场景的业务结果。
        assertThat(countAfterExpiredWindow).isEqualTo(1);

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(login(USERNAME, PASSWORD)).andExpect(status().isOk());
        // 取得JDBC 数据库访问器经 queryForObject 处理得到的业务值，保存为countAfterSuccess供后续使用。
        Integer countAfterSuccess = jdbcTemplate.queryForObject(
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "SELECT failed_login_count FROM sys_user WHERE username = ?",
                // 传入当前表达式确定的业务值，对应上方调用或结果构造中的参数。
                Integer.class,
                // 向上方调用传入USERNAME。
                USERNAME);
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(countAfterSuccess).isZero();
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 spoofedForwardedIpCannotBypassAtomicRedisLimit：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void spoofedForwardedIpCannotBypassAtomicRedisLimit() throws Exception {
        // 逐项处理当前集合中的元素，使每条记录遵循相同业务规则。
        for (int attempt = 1; attempt <= 20; attempt++) {
            // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
            mockMvc.perform(login("unknown_" + attempt, "wrong-password")
                            // 写入响应头。
                            .header("X-Forwarded-For", "198.51.100." + attempt))
                    // 断言 HTTP 状态为 401 未认证。
                    .andExpect(status().isUnauthorized());
        }

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(login("unknown_21", "wrong-password")
                        // 写入响应头。
                        .header("X-Forwarded-For", "203.0.113.21"))
                // 断言 HTTP 状态为 429 请求过频。
                .andExpect(status().isTooManyRequests())
                // 核对响应头或响应内容符合本场景的公开协议。
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-008"));
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证密文内容或用途被篡改时认证校验失败，不返回明文。
    void accessTokenAuthenticatesMeAndTamperingIsRejected() throws Exception {
        // 取得当前表达式确定的业务值，保存为认证会话供后续使用。
        BrowserSession session = loginSession();

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(get("/api/v1/auth/me")
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.username符合本场景的公开协议。
                .andExpect(jsonPath("$.data.username").value(USERNAME))
                // 核对响应 JSON 字段 $.data.roles[0]符合本场景的公开协议。
                .andExpect(jsonPath("$.data.roles[0]").value("CUSTOMER"))
                // 核对响应 JSON 字段 $.data.permissions符合本场景的公开协议。
                .andExpect(jsonPath("$.data.permissions", hasItem("catalog:read")))
                // 核对响应 JSON 字段 $.data.permissions符合本场景的公开协议。
                .andExpect(jsonPath("$.data.permissions", hasItem("cart:manage-own")));

        // 取得认证会话经 accessToken 处理得到的业务值，保存为tokenParts供后续使用。
        String[] tokenParts = session.accessToken().split("\\.");
        // 取得Base64 编码或解码结果，保存为tamperedSignature供后续使用。
        byte[] tamperedSignature = Base64.getUrlDecoder().decode(tokenParts[2]);
        // 翻转密文中的一个比特模拟篡改，后续应验证 GCM 认证失败。
        tamperedSignature[0] ^= 1;
        // 取得按当前业务参数计算或拼接得到的值，保存为用于篡改测试的密文字节副本供后续使用。
        String tampered = tokenParts[0] + "." + tokenParts[1] + "."
                // 续接业务编号、审计 JSON 或知识正文中的固定分隔符和已有值。
                + Base64.getUrlEncoder().withoutPadding().encodeToString(tamperedSignature);
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(get("/api/v1/auth/me")
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tampered))
                // 断言 HTTP 状态为 401 未认证。
                .andExpect(status().isUnauthorized())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-004"));
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void rbacCacheUsesMysqlAsSourceAndSupportsExplicitInvalidation() throws Exception {
        // 取得当前表达式确定的业务值，保存为认证会话供后续使用。
        BrowserSession session = loginSession();
        // 取得JDBC 数据库访问器经 queryForObject 处理得到的业务值，保存为用户 ID供后续使用。
        Long userId = jdbcTemplate.queryForObject(
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "SELECT id FROM sys_user WHERE username = ?", Long.class, USERNAME);

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(get("/api/v1/auth/me")
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.permissions符合本场景的公开协议。
                .andExpect(jsonPath("$.data.permissions", hasItem("cart:manage-own")));

        // 查询角色权限关联、角色、权限。
        jdbcTemplate.update("""
                DELETE rp FROM sys_role_permission rp
                JOIN sys_role r ON r.id = rp.role_id
                JOIN sys_permission p ON p.id = rp.permission_id
                WHERE r.role_code = 'CUSTOMER'
                  AND p.permission_code = 'cart:manage-own'
                """);
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
            mockMvc.perform(get("/api/v1/auth/me")
                            // 写入响应头。
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
                    // 断言 HTTP 状态为 200 成功。
                    .andExpect(status().isOk())
                    // 核对响应 JSON 字段 $.data.permissions符合本场景的公开协议。
                    .andExpect(jsonPath("$.data.permissions", hasItem("cart:manage-own")));

            // 使用户权限快照缓存失效。
            rbacService.invalidate(userId);
            // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
            mockMvc.perform(get("/api/v1/auth/me")
                            // 写入响应头。
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
                    // 断言 HTTP 状态为 200 成功。
                    .andExpect(status().isOk())
                    // 核对响应 JSON 字段 $.data.permissions符合本场景的公开协议。
                    .andExpect(jsonPath("$.data.permissions", not(hasItem("cart:manage-own"))));
        // 无论成功失败都释放本次处理持有的临时资源。
        } finally {
            // 查询角色权限关联、角色、权限。
            jdbcTemplate.update("""
                    INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
                    SELECT r.id, p.id
                    FROM sys_role r
                    JOIN sys_permission p ON p.permission_code = 'cart:manage-own'
                    WHERE r.role_code = 'CUSTOMER'
                    """);
            // 使用户权限快照缓存失效。
            rbacService.invalidate(userId);
        }
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证过期版本、状态竞争或唯一约束冲突不能被当作成功。
    void staleJwtRolesCannotBypassDatabaseBackedMethodAuthorization() throws Exception {
        // 取得当前表达式确定的业务值，保存为认证会话供后续使用。
        BrowserSession session = loginSession();
        // 取得JDBC 数据库访问器经 queryForObject 处理得到的业务值，保存为用户 ID供后续使用。
        Long userId = jdbcTemplate.queryForObject(
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "SELECT id FROM sys_user WHERE username = ?", Long.class, USERNAME);
        // 按条件删除用户角色关联关联记录；动态值通过参数绑定传入。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", userId);
        // 向角色写入记录；动态值通过参数绑定传入。
        jdbcTemplate.update("""
                INSERT INTO sys_role
                  (id, role_code, role_name, description, built_in, status)
                VALUES (?, ?, 'Login test no access', 'Integration-test role', 0, 'ACTIVE')
                """, NO_ACCESS_ROLE_ID, NO_ACCESS_ROLE);
        // 查询当前业务数据。
        jdbcTemplate.update(
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "INSERT INTO sys_user_role (user_id, role_id) VALUES (?, ?)",
                // 传入用户 ID，对应上方调用或结果构造中的参数。
                userId,
                // 向上方调用传入NO_ACCESS_ROLE_ID。
                NO_ACCESS_ROLE_ID);

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(get("/api/v1/auth/me")
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
                // 断言 HTTP 状态为 403 权限不足。
                .andExpect(status().isForbidden())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void disabledAccountCannotUseAnUnexpiredAccessTokenAfterCacheInvalidation() throws Exception {
        // 取得当前表达式确定的业务值，保存为认证会话供后续使用。
        BrowserSession session = loginSession();
        // 取得JDBC 数据库访问器经 queryForObject 处理得到的业务值，保存为用户 ID供后续使用。
        Long userId = jdbcTemplate.queryForObject(
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "SELECT id FROM sys_user WHERE username = ?", Long.class, USERNAME);

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(get("/api/v1/auth/me")
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk());

        // 按条件更新用户；动态值通过参数绑定传入。
        jdbcTemplate.update("UPDATE sys_user SET status = 'DISABLED' WHERE id = ?", userId);
        // 使用户权限快照缓存失效。
        rbacService.invalidate(userId);
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
            mockMvc.perform(get("/api/v1/auth/me")
                            // 写入响应头。
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
                    // 断言 HTTP 状态为 401 未认证。
                    .andExpect(status().isUnauthorized())
                    // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                    .andExpect(jsonPath("$.code").value("ERR-004"));
        // 无论成功失败都释放本次处理持有的临时资源。
        } finally {
            // 按条件更新用户；动态值通过参数绑定传入。
            jdbcTemplate.update("UPDATE sys_user SET status = 'ACTIVE' WHERE id = ?", userId);
            // 使用户权限快照缓存失效。
            rbacService.invalidate(userId);
        }
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 refreshRotatesTokenAndReplayRevokesTheWholeFamily：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void refreshRotatesTokenAndReplayRevokesTheWholeFamily() throws Exception {
        // 取得当前表达式确定的业务值，保存为original供后续使用。
        BrowserSession original = loginSession();
        // 查询刷新会话、用户；动态值通过参数绑定传入。
        String familyId = jdbcTemplate.queryForObject("""
                SELECT s.token_family_id
                FROM sys_auth_session s
                JOIN sys_user u ON u.id = s.user_id
                WHERE u.username = ? AND s.status = 'ACTIVE'
                """, String.class, USERNAME);

        // 取得模拟 HTTP 请求入口经 perform 处理得到的业务值，保存为refreshedResult供后续使用。
        MvcResult refreshedResult = mockMvc.perform(refresh(original, ORIGIN, original.csrfToken()))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.accessToken符合本场景的公开协议。
                .andExpect(jsonPath("$.data.accessToken").isString())
                // 取得模拟请求响应，供后续提取资源 ID、令牌或检查响应内容。
                .andReturn();
        // 取得当前表达式确定的业务值，保存为refreshed供后续使用。
        BrowserSession refreshed = browserSession(refreshedResult);

        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(refreshed.refreshToken()).isNotEqualTo(original.refreshToken());
        // 查询刷新会话；动态值通过参数绑定传入。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_auth_session
                WHERE token_family_id = ? AND status = 'ROTATED'
                """, Integer.class, familyId)).isEqualTo(1);
        // 查询刷新会话；动态值通过参数绑定传入。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_auth_session
                WHERE token_family_id = ? AND status = 'ACTIVE'
                """, Integer.class, familyId)).isEqualTo(1);

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(refresh(original, ORIGIN, original.csrfToken()))
                // 断言 HTTP 状态为 401 未认证。
                .andExpect(status().isUnauthorized())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-004"));

        // 查询刷新会话；动态值通过参数绑定传入。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_auth_session
                WHERE token_family_id = ? AND status = 'REVOKED'
                """, Integer.class, familyId)).isEqualTo(2);
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(refresh(refreshed, ORIGIN, refreshed.csrfToken()))
                // 断言 HTTP 状态为 401 未认证。
                .andExpect(status().isUnauthorized());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 refreshRejectsMissingCsrfAndUntrustedOriginWithoutRotating：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void refreshRejectsMissingCsrfAndUntrustedOriginWithoutRotating() throws Exception {
        // 取得当前表达式确定的业务值，保存为认证会话供后续使用。
        BrowserSession session = loginSession();

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(post("/api/v1/auth/refresh")
                        // 向上方调用传入认证会话经 cookies 处理得到的业务值。
                        .cookie(session.cookies())
                        // 写入响应头。
                        .header(HttpHeaders.ORIGIN, ORIGIN))
                // 断言 HTTP 状态为 403 权限不足。
                .andExpect(status().isForbidden())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-003"));

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(refresh(session, "https://evil.example", session.csrfToken()))
                // 断言 HTTP 状态为 403 权限不足。
                .andExpect(status().isForbidden());

        // 查询刷新会话、用户；动态值通过参数绑定传入。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM sys_auth_session s
                JOIN sys_user u ON u.id = s.user_id
                WHERE u.username = ? AND s.status = 'ACTIVE'
                """, Integer.class, USERNAME)).isEqualTo(1);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 logoutRevokesFamilyAndClearsBothCookies：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void logoutRevokesFamilyAndClearsBothCookies() throws Exception {
        // 取得当前表达式确定的业务值，保存为认证会话供后续使用。
        BrowserSession session = loginSession();

        // 取得按当前业务参数计算或拼接得到的值，保存为logout供后续使用。
        MvcResult logout = mockMvc.perform(post("/api/v1/auth/logout")
                        // 向上方调用传入认证会话经 cookies 处理得到的业务值。
                        .cookie(session.cookies())
                        // 写入响应头。
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        // 写入响应头。
                        .header(ApiHeaders.CSRF_TOKEN, session.csrfToken()))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk())
                // 取得模拟请求响应，供后续提取资源 ID、令牌或检查响应内容。
                .andReturn();

        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(logout.getResponse().getHeaders(HttpHeaders.SET_COOKIE))
                // 断言集合条数符合当前分页、历史或过滤场景。
                .hasSize(3)
                // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
                .allSatisfy(header -> assertThat(header).contains("Max-Age=0"));
        // 查询刷新会话、用户；动态值通过参数绑定传入。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM sys_auth_session s
                JOIN sys_user u ON u.id = s.user_id
                WHERE u.username = ? AND s.status = 'REVOKED'
                """, Integer.class, USERNAME)).isEqualTo(1);
    }

    // registerUser。
    private void registerUser() throws Exception {
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(post("/api/v1/auth/register")
                        // 声明响应内容类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 将本场景 JSON 数据写入 HTTP 请求体。
                        .content("""
                                {
                                  "username": "%s",
                                  "phone": "%s",
                                  "password": "%s",
                                  "agree": true
                                }
                                """.formatted(USERNAME, PHONE, PASSWORD)))
                // 断言 HTTP 状态为 201 创建成功。
                .andExpect(status().isCreated());
    }

    // 校验账号、密码、限流与锁定状态。
    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder login(
            // 接收登录账号或账号记录，供本方法或记录组件使用。
            String account,
            // 接收原始密码参数，供本方法或记录组件使用。
            String password) {
        // 返回按当前业务参数计算或拼接得到的值。
        return post("/api/v1/auth/login")
                // 声明响应内容类型。
                .contentType(MediaType.APPLICATION_JSON)
                // 将本场景 JSON 数据写入 HTTP 请求体。
                .content("""
                        {"account":"%s","password":"%s"}
                        """.formatted(account, password));
    }

    // 校验并轮换刷新会话，签发新访问令牌。
    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder refresh(
            // 接收认证会话，供本方法或记录组件使用。
            BrowserSession session,
            // 接收origin，供本方法或记录组件使用。
            String origin,
            // 接收CSRF 校验值，供本方法或记录组件使用。
            String csrfToken) {
        // 返回按当前业务参数计算或拼接得到的值。
        return post("/api/v1/auth/refresh")
                // 向上方调用传入认证会话经 cookies 处理得到的业务值。
                .cookie(session.cookies())
                // 写入响应头。
                .header(HttpHeaders.ORIGIN, origin)
                // 写入响应头。
                .header(ApiHeaders.CSRF_TOKEN, csrfToken);
    }

    // loginSession。
    private BrowserSession loginSession() throws Exception {
        // 取得模拟 HTTP 请求入口经 perform 处理得到的业务值，保存为本次处理结果供后续使用。
        MvcResult result = mockMvc.perform(login(USERNAME, PASSWORD))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk())
                // 取得模拟请求响应，供后续提取资源 ID、令牌或检查响应内容。
                .andReturn();
        // 取得本次处理结果经 getResponse 处理得到的业务值，保存为setCookies供后续使用。
        List<String> setCookies = result.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(setCookies).anySatisfy(header -> assertThat(header)
                // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
                .startsWith(REFRESH_COOKIE + "=")
                // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
                .contains("HttpOnly", "SameSite=Strict", "Path=/api/v1/auth"));
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(setCookies).anySatisfy(header -> assertThat(header)
                // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
                .startsWith(CSRF_COOKIE + "=")
                // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
                .doesNotContain("HttpOnly")
                // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
                .contains("SameSite=Strict", "Path=/;")
                // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
                .doesNotContain("Max-Age=0"));
        // 返回当前表达式确定的业务值。
        return browserSession(result);
    }

    // browserSession。
    private BrowserSession browserSession(MvcResult result) throws Exception {
        // 取得JSON 文本解析出的树节点，保存为配置 JSON 文本供后续使用。
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        // 构造并返回BrowserSession对象，字段按下方实参组织。
        return new BrowserSession(
                // 传入配置 JSON 文本经 path 处理得到的业务值，对应上方调用或结果构造中的参数。
                json.path("data").path("accessToken").asText(),
                // 按名称查找请求 Cookie 并返回可选值。
                cookieValue(result, REFRESH_COOKIE),
                // 按名称查找请求 Cookie 并返回可选值。
                cookieValue(result, CSRF_COOKIE));
    }

    // 按名称查找请求 Cookie 并返回可选值。
    private String cookieValue(MvcResult result, String name) {
        // 取得按当前业务参数计算或拼接得到的值，保存为prefix供后续使用。
        String prefix = name + "=";
        // 返回按映射、过滤或排序规则处理后的集合。
        return result.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                // 仅保留满足此业务条件的元素。
                .filter(header -> header.startsWith(prefix))
                // 仅保留满足此业务条件的元素。
                .filter(header -> !header.contains("Max-Age=0"))
                // 把当前元素转换为响应、业务值或视图。
                .map(header -> header.substring(prefix.length(), header.indexOf(';')))
                // 取首个符合条件的记录。
                .findFirst()
                // 缺少所需记录时抛出约定异常。
                .orElseThrow();
    }

    // errorSignature。
    private String errorSignature(MvcResult result) throws Exception {
        // 取得本次处理结果经 getResponse 处理得到的业务值，保存为body供后续使用。
        String body = result.getResponse().getContentAsString();
        // 取得JSON 文本解析出的树节点，保存为配置 JSON 文本供后续使用。
        JsonNode json = objectMapper.readTree(body);
        // 返回按当前业务参数计算或拼接得到的值。
        return json.path("code").asText() + "|" + json.path("message").asText();
    }

    // base64。
    private static String base64(String value) {
        // 返回UTF-8 编码的文本字节。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    // 以不可变记录承载登录请求的 BrowserSession，供层间传递或形成快照。
    private record BrowserSession(String accessToken, String refreshToken, String csrfToken) {

        // cookies。
        Cookie[] cookies() {
            // 构造并返回Cookie对象，字段按下方实参组织。
            return new Cookie[] {
                // 传入Cookie对象，对应上方调用或结果构造中的参数。
                new Cookie(REFRESH_COOKIE, refreshToken),
                // 传入Cookie对象，对应上方调用或结果构造中的参数。
                new Cookie(CSRF_COOKIE, csrfToken)
            };
        }
    }
}
