// 声明Registration所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 post：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
// 引入 header：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
// 引入 jsonPath：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 status：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入 MobileProtector：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.MobileProtector;
// 引入 JwtTestKeys：相关业务模块提供的类型或工具。
import com.example.smartmall.test.JwtTestKeys;
// 引入 StandardCharsets：处理 UTF-8 文本、二进制缓冲区或临时导出文件。
import java.nio.charset.StandardCharsets;
// 引入 Base64：使用集合、可选值、编码及文本工具。
import java.util.Base64;
// 引入 Map：使用集合、可选值、编码及文本工具。
import java.util.Map;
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
// 引入 PasswordEncoder：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.crypto.password.PasswordEncoder;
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
@SpringBootTest
// 通过该注解声明框架绑定、测试配置或映射规则。
@AutoConfigureMockMvc
// 为集成测试管理外部依赖容器的生命周期。
@Testcontainers
// 覆盖Registration的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class RegistrationIT {

    // 约定 PHONE：Registration使用的固定参数，集中约束 PHONE 的取值。
    private static final String PHONE = "13800138000";
    // 约定 PASSWORD：Registration使用的固定参数，集中约束 PASSWORD 的取值。
    private static final String PASSWORD = "correct-horse-battery-staple";
    // 约定 ENCRYPTION_KEY：Registration使用的固定参数，集中约束 ENCRYPTION_KEY 的取值。
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    // 约定 HMAC_KEY：Registration使用的固定参数，集中约束 HMAC_KEY 的取值。
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    // 声明测试所使用的容器依赖。
    @Container
    // 约定 MYSQL：复用本业务的基础查询或授权 SQL 片段。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 传入DockerImageName经 parse 处理得到的业务值，对应上方调用或结果构造中的参数。
            DockerImageName.parse("mysql:8.0.36"))
            // 指定当前集成测试独立使用的数据库名。
            .withDatabaseName("smart_mall_registration_it")
            // 设置仅用于测试容器的合成数据库用户名。
            .withUsername("smart_mall_test")
            // 设置仅用于测试容器的合成数据库密码。
            .withPassword("smart_mall_test_password");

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
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        // 向测试动态属性注册器追加本条数据或绑定参数。
        registry.add("management.health.redis.enabled", () -> "false");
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
    // 声明密码散列与匹配组件，用于当前请求、记录组件或方法参数传递。
    private PasswordEncoder passwordEncoder;

    // 由 Spring 注入构造器或测试需要的依赖实例。
    @Autowired
    // 声明手机号加解密组件，用于当前请求、记录组件或方法参数传递。
    private MobileProtector mobileProtector;

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 registrationPersistsProtectedAccountAndCustomerRole：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void registrationPersistsProtectedAccountAndCustomerRole() throws Exception {
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(post("/api/v1/auth/register")
                        // 声明响应内容类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 将本场景 JSON 数据写入 HTTP 请求体。
                        .content(registrationJson("Alice_001", PHONE, PASSWORD, true)))
                // 断言 HTTP 状态为 201 创建成功。
                .andExpect(status().isCreated())
                // 核对响应头或响应内容符合本场景的公开协议。
                .andExpect(header().string("Location", "/api/v1/auth/me"))
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("0"))
                // 核对响应 JSON 字段 $.data.user.id符合本场景的公开协议。
                .andExpect(jsonPath("$.data.user.id").isString())
                // 核对响应 JSON 字段 $.data.user.username符合本场景的公开协议。
                .andExpect(jsonPath("$.data.user.username").value("alice_001"))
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
                // 核对响应 JSON 字段 $.data.user.phone符合本场景的公开协议。
                .andExpect(jsonPath("$.data.user.phone").doesNotExist())
                // 核对响应 JSON 字段 $.data.user.password符合本场景的公开协议。
                .andExpect(jsonPath("$.data.user.password").doesNotExist());

        // 查询用户；动态值通过参数绑定传入。
        Map<String, Object> row = jdbcTemplate.queryForMap("""
                SELECT id, mobile_cipher, mobile_hash, password_hash
                FROM sys_user
                WHERE username = ?
                """, "alice_001");

        // 取得单条查询结果经 get 处理得到的业务值，保存为加密后的字节数据供后续使用。
        byte[] cipherText = (byte[]) row.get("mobile_cipher");
        // 取得单条查询结果经 get 处理得到的业务值，保存为手机号查询摘要供后续使用。
        byte[] mobileHash = (byte[]) row.get("mobile_hash");
        // 取得单条查询结果经 get 处理得到的业务值，保存为不可逆密码散列供后续使用。
        String passwordHash = (String) row.get("password_hash");

        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(new String(cipherText, StandardCharsets.UTF_8)).doesNotContain(PHONE);
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(mobileHash).containsExactly(mobileProtector.protect(PHONE).lookupHash());
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(passwordHash).startsWith("$2");
        // 断言当前业务条件成立。
        assertThat(passwordEncoder.matches(PASSWORD, passwordHash)).isTrue();
        // 查询用户角色关联、角色；动态值通过参数绑定传入。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM sys_user_role ur
                JOIN sys_role r ON r.id = ur.role_id
                WHERE ur.user_id = ? AND r.role_code = 'CUSTOMER'
                """, Integer.class, row.get("id"))).isEqualTo(1);
        // 查询刷新会话；动态值通过参数绑定传入。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_auth_session
                WHERE user_id = ? AND status = 'ACTIVE'
                """, Integer.class, row.get("id"))).isEqualTo(1);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证过期版本、状态竞争或唯一约束冲突不能被当作成功。
    void duplicateUsernameOrPhoneReturnsGenericConflict() throws Exception {
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(post("/api/v1/auth/register")
                        // 声明响应内容类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 将本场景 JSON 数据写入 HTTP 请求体。
                        .content(registrationJson("Duplicate_User", "13900139000", PASSWORD, true)))
                // 断言 HTTP 状态为 201 创建成功。
                .andExpect(status().isCreated());

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(post("/api/v1/auth/register")
                        // 声明响应内容类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 将本场景 JSON 数据写入 HTTP 请求体。
                        .content(registrationJson("duplicate_user", "13700137000", PASSWORD, true)))
                // 断言 HTTP 状态为 409 状态冲突。
                .andExpect(status().isConflict())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-006"))
                // 核对响应 JSON 字段 $.message符合本场景的公开协议。
                .andExpect(jsonPath("$.message")
                        // 向上方调用传入当前表达式确定的业务值。
                        .value("An account with the supplied credentials already exists."));

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(post("/api/v1/auth/register")
                        // 声明响应内容类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 将本场景 JSON 数据写入 HTTP 请求体。
                        .content(registrationJson("another_user", "13900139000", PASSWORD, true)))
                // 断言 HTTP 状态为 409 状态冲突。
                .andExpect(status().isConflict())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-006"));
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void invalidRegistrationReturnsFieldErrorsWithoutWritingUser() throws Exception {
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(post("/api/v1/auth/register")
                        // 声明响应内容类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 将本场景 JSON 数据写入 HTTP 请求体。
                        .content(registrationJson("x!", "123", "short", false)))
                // 断言 HTTP 状态为 400 参数错误。
                .andExpect(status().isBadRequest())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-001"))
                // 核对响应 JSON 字段 $.fieldErrors.length()符合本场景的公开协议。
                .andExpect(jsonPath("$.fieldErrors.length()").value(5));

        // 取得JDBC 数据库访问器经 queryForObject 处理得到的业务值，保存为用户仓储供后续使用。
        Integer users = jdbcTemplate.queryForObject(
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "SELECT COUNT(*) FROM sys_user WHERE username = 'x!'", Integer.class);
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(users).isZero();
    }

    // registrationJson。
    private static String registrationJson(
            // 接收规范化用户名，供本方法或记录组件使用。
            String username,
            // 接收手机号，供本方法或记录组件使用。
            String phone,
            // 接收原始密码参数，供本方法或记录组件使用。
            String password,
            // 接收agree，供本方法或记录组件使用。
            boolean agree) {
        // 查询当前业务数据。
        return """
                {
                  "username": "%s",
                  "phone": "%s",
                  "password": "%s",
                  "agree": %s
                }
                """.formatted(username, phone, password, agree);
    }

    // base64。
    private static String base64(String value) {
        // 返回UTF-8 编码的文本字节。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
