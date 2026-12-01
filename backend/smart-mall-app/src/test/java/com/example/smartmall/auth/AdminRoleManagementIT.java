// 声明RoleManagement所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 get：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 引入 put：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
// 引入 jsonPath：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 status：构造 Spring 测试上下文或模拟 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入 AccessTokenIssuer：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AccessTokenIssuer;
// 引入 JwtTestKeys：相关业务模块提供的类型或工具。
import com.example.smartmall.test.JwtTestKeys;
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
@SpringBootTest(properties = {"smart-mall.rag.recovery.enabled=false",
        // 传入约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false"})
// 通过该注解声明框架绑定、测试配置或映射规则。
@AutoConfigureMockMvc
// 为集成测试管理外部依赖容器的生命周期。
@Testcontainers
// 通过该注解声明框架绑定、测试配置或映射规则。
@org.springframework.test.annotation.DirtiesContext(classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
// 覆盖RoleManagement的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AdminRoleManagementIT {

    // 由 Spring 注入构造器或测试需要的依赖实例。
    @Autowired private javax.sql.DataSource faultDataSource;
    // 通过该注解声明框架绑定、测试配置或映射规则。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    // 声明faultRepository，用于当前请求、记录组件或方法参数传递。
    private com.example.smartmall.auth.infrastructure.JdbcUserRoleAdministrationRepository faultRepository;

    // 约定 ADMIN_A_ID：RoleManagement使用的固定参数，集中约束 ADMIN_A_ID 的取值。
    private static final long ADMIN_A_ID = 9_100_000_000_000_001L;
    // 约定 ADMIN_B_ID：RoleManagement使用的固定参数，集中约束 ADMIN_B_ID 的取值。
    private static final long ADMIN_B_ID = 9_100_000_000_000_002L;
    // 约定 CUSTOMER_ID：RoleManagement使用的固定参数，集中约束 CUSTOMER_ID 的取值。
    private static final long CUSTOMER_ID = 9_100_000_000_000_003L;
    // 约定 CUSTOMER_B_ID：RoleManagement使用的固定参数，集中约束 CUSTOMER_B_ID 的取值。
    private static final long CUSTOMER_B_ID = 9_100_000_000_000_004L;
    // 约定 CUSTOMER_ROLE_ID：RoleManagement使用的固定参数，集中约束 CUSTOMER_ROLE_ID 的取值。
    private static final long CUSTOMER_ROLE_ID = 1L;
    // 约定 CUSTOMER_SERVICE_ROLE_ID：RoleManagement使用的固定参数，集中约束 CUSTOMER_SERVICE_ROLE_ID 的取值。
    private static final long CUSTOMER_SERVICE_ROLE_ID = 2L;
    // 约定 PLATFORM_ADMIN_ROLE_ID：RoleManagement使用的固定参数，集中约束 PLATFORM_ADMIN_ROLE_ID 的取值。
    private static final long PLATFORM_ADMIN_ROLE_ID = 5L;
    // 约定 ENCRYPTION_KEY：RoleManagement使用的固定参数，集中约束 ENCRYPTION_KEY 的取值。
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    // 约定 HMAC_KEY：RoleManagement使用的固定参数，集中约束 HMAC_KEY 的取值。
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");
    // 约定 TEST_USER_IDS：RoleManagement使用的固定参数，集中约束 TEST_USER_IDS 的取值。
    private static final long[] TEST_USER_IDS = {
        // 传入ADMIN_A_ID、ADMIN_B_ID、CUSTOMER_ID、CUSTOMER_B_ID，按上方方法或记录构造器的参数顺序绑定。
        ADMIN_A_ID, ADMIN_B_ID, CUSTOMER_ID, CUSTOMER_B_ID
    };

    // 声明测试所使用的容器依赖。
    @Container
    // 约定 MYSQL：复用本业务的基础查询或授权 SQL 片段。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 传入DockerImageName经 parse 处理得到的业务值，对应上方调用或结果构造中的参数。
            DockerImageName.parse("mysql:8.0.36"))
            // 指定当前集成测试独立使用的数据库名。
            .withDatabaseName("smart_mall_admin_role_it")
            // 设置仅用于测试容器的合成数据库用户名。
            .withUsername("smart_mall_test")
            // 设置仅用于测试容器的合成数据库密码。
            .withPassword("smart_mall_test_password")
            // 为当前测试容器配置启动参数。
            .withCommand("--log-bin-trust-function-creators=1");

    // 声明测试所使用的容器依赖。
    @Container
    // 约定 REDIS：RoleManagement使用的固定参数，集中约束 REDIS 的取值。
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

    // 每个用例运行前准备独立的测试前置条件。
    @BeforeEach
    // resetState。
    void resetState() {
        // 执行参数化数据库查询，并按下方映射函数读取结果。
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS test_reject_role_audit");
        // 清除本集成测试的权限缓存，避免前一场景影响当前授权。
        clearRbacCache();
        // 按测试预留 ID 清理前次创建的夹具数据。
        deleteTestData();
        // 向测试数据库插入合成用户，并配置测试所需角色关系。
        createUser(ADMIN_A_ID, "admin_role_a", "ACTIVE");
        // 向测试数据库插入合成用户，并配置测试所需角色关系。
        createUser(ADMIN_B_ID, "admin_role_b", "ACTIVE");
        // 向测试数据库插入合成用户，并配置测试所需角色关系。
        createUser(CUSTOMER_ID, "role_customer_a", "ACTIVE");
        // 向测试数据库插入合成用户，并配置测试所需角色关系。
        createUser(CUSTOMER_B_ID, "role_customer_b", "ACTIVE");
        // 建立新用户与默认角色的关联。
        assignRole(ADMIN_A_ID, PLATFORM_ADMIN_ROLE_ID);
        // 建立新用户与默认角色的关联。
        assignRole(ADMIN_B_ID, PLATFORM_ADMIN_ROLE_ID);
        // 建立新用户与默认角色的关联。
        assignRole(CUSTOMER_ID, CUSTOMER_ROLE_ID);
        // 建立新用户与默认角色的关联。
        assignRole(CUSTOMER_B_ID, CUSTOMER_ROLE_ID);
    }

    // 通过该注解声明框架绑定、测试配置或映射规则。
    @AfterEach
    // cleanFailureTrigger。
    void cleanFailureTrigger() {
        // 执行参数化数据库查询，并按下方映射函数读取结果。
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS test_reject_role_audit");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证按该业务的完整实时权限范围过滤结果并阻止越权访问。
    void userWithoutRbacPermissionIsDeniedWithoutWriting() throws Exception {
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(replaceRoles(CUSTOMER_ID, token(CUSTOMER_B_ID, "role_customer_b"),
                        // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                        "CUSTOMER_SERVICE"))
                // 断言 HTTP 状态为 403 权限不足。
                .andExpect(status().isForbidden())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-003"));

        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(roleCodes(CUSTOMER_ID)).containsExactly("CUSTOMER");
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(auditCount(CUSTOMER_ID)).isZero();
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void administratorReplacesRolesRevokesSessionsInvalidatesCacheAndWritesRedactedAudit()
            // 声明底层数据库或密码学操作可能抛出的受检异常，交由调用方捕获处理。
            throws Exception {
        // 取得签发指定测试用户的合成访问令牌的结果，保存为targetToken供后续使用。
        String targetToken = token(CUSTOMER_ID, "role_customer_a");
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(get("/api/v1/auth/me")
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, bearer(targetToken)))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.roles[0]符合本场景的公开协议。
                .andExpect(jsonPath("$.data.roles[0]").value("CUSTOMER"));
        // 向测试数据库插入指定状态的合成刷新会话。
        insertSession(101L, CUSTOMER_ID, "01TESTFAMILYA0000000000000", "active", "ACTIVE");
        // 向测试数据库插入指定状态的合成刷新会话。
        insertSession(102L, CUSTOMER_ID, "01TESTFAMILYA0000000000000", "rotated", "ROTATED");
        // 向测试数据库插入指定状态的合成刷新会话。
        insertSession(103L, CUSTOMER_ID, "01TESTFAMILYB0000000000000", "revoked", "REVOKED");

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(replaceRoles(CUSTOMER_ID, token(ADMIN_A_ID, "admin_role_a"),
                        // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                        "CUSTOMER_SERVICE"))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("0"))
                // 核对响应 JSON 字段 $.data.userId符合本场景的公开协议。
                .andExpect(jsonPath("$.data.userId").value(Long.toString(CUSTOMER_ID)))
                // 核对响应 JSON 字段 $.data.roleCodes[0]符合本场景的公开协议。
                .andExpect(jsonPath("$.data.roleCodes[0]").value("CUSTOMER_SERVICE"))
                // 核对响应 JSON 字段 $.data.changed符合本场景的公开协议。
                .andExpect(jsonPath("$.data.changed").value(true));

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(get("/api/v1/auth/me")
                        // 写入响应头。
                        .header(HttpHeaders.AUTHORIZATION, bearer(targetToken)))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.roles[0]符合本场景的公开协议。
                .andExpect(jsonPath("$.data.roles[0]").value("CUSTOMER_SERVICE"))
                // 核对响应 JSON 字段 $.data.permissions[?(@ == 'cs-conversation:read')]符合本场景的公开协议。
                .andExpect(jsonPath("$.data.permissions[?(@ == 'cs-conversation:read')]").exists())
                // 核对响应 JSON 字段 $.data.permissions[?(@ == 'cart:manage-own')]符合本场景的公开协议。
                .andExpect(jsonPath("$.data.permissions[?(@ == 'cart:manage-own')]").doesNotExist());

        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(roleCodes(CUSTOMER_ID)).containsExactly("CUSTOMER_SERVICE");
        // 查询刷新会话；动态值通过参数绑定传入。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_auth_session
                WHERE user_id = ? AND status = 'REVOKED' AND revoked_at IS NOT NULL
                """, Integer.class, CUSTOMER_ID)).isEqualTo(2);

        // 查询审计日志；动态值通过参数绑定传入。
        var audit = jdbcTemplate.queryForMap("""
                SELECT actor_user_id, actor_role_code, action_code, result_code,
                       CAST(before_json AS CHAR) AS before_json,
                       CAST(after_json AS CHAR) AS after_json,
                       ip_hash, user_agent_hash
                FROM sys_audit_log
                WHERE target_type = 'SYS_USER' AND target_id = ?
                """, Long.toString(CUSTOMER_ID));
        // 断言实际值等于预期 ADMIN_A_ID，核对当前场景的业务结果。
        assertThat(((Number) audit.get("actor_user_id")).longValue()).isEqualTo(ADMIN_A_ID);
        // 断言实际值等于预期 "PLATFORM_ADMIN"，核对当前场景的业务结果。
        assertThat(audit.get("actor_role_code")).isEqualTo("PLATFORM_ADMIN");
        // 断言实际值等于预期 "USER_ROLES_REPLACED"，核对当前场景的业务结果。
        assertThat(audit.get("action_code")).isEqualTo("USER_ROLES_REPLACED");
        // 断言实际值等于预期 "SUCCESS"，核对当前场景的业务结果。
        assertThat(audit.get("result_code")).isEqualTo("SUCCESS");
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat((String) audit.get("before_json")).contains("CUSTOMER").doesNotContain("role_customer_a");
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat((String) audit.get("after_json")).contains("CUSTOMER_SERVICE").doesNotContain("admin_role_a");
        // 断言可选字段保持为空，未泄露或生成不应出现的数据。
        assertThat(audit.get("ip_hash")).isNull();
        // 断言可选字段保持为空，未泄露或生成不应出现的数据。
        assertThat(audit.get("user_agent_hash")).isNull();
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void invalidRoleRollsBackWithoutRevokingSessionOrWritingAudit() throws Exception {
        // 向测试数据库插入指定状态的合成刷新会话。
        insertSession(201L, CUSTOMER_ID, "01TESTFAMILYC0000000000000", "invalid-role", "ACTIVE");

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(replaceRoles(CUSTOMER_ID, token(ADMIN_A_ID, "admin_role_a"),
                        // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                        "UNKNOWN_ROLE"))
                // 核对响应头或响应内容符合本场景的公开协议。
                .andExpect(status().isUnprocessableEntity())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-007"));

        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(roleCodes(CUSTOMER_ID)).containsExactly("CUSTOMER");
        // 断言实际值等于预期 "ACTIVE"，核对当前场景的业务结果。
        assertThat(sessionStatus(201L)).isEqualTo("ACTIVE");
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(auditCount(CUSTOMER_ID)).isZero();
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 missingUserReturnsNotFound：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void missingUserReturnsNotFound() throws Exception {
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(replaceRoles(9_199_999_999_999_999L,
                        // 签发指定测试用户的合成访问令牌。
                        token(ADMIN_A_ID, "admin_role_a"), "CUSTOMER"))
                // 核对响应头或响应内容符合本场景的公开协议。
                .andExpect(status().isNotFound())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-005"));
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 lastActivePlatformAdministratorCannotBeDemoted：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void lastActivePlatformAdministratorCannotBeDemoted() throws Exception {
        // 按条件删除用户角色关联关联记录；动态值通过参数绑定传入。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", ADMIN_B_ID);
        // 建立新用户与默认角色的关联。
        assignRole(ADMIN_B_ID, CUSTOMER_ROLE_ID);

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(replaceRoles(ADMIN_A_ID, token(ADMIN_A_ID, "admin_role_a"),
                        // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                        "CUSTOMER"))
                // 断言 HTTP 状态为 409 状态冲突。
                .andExpect(status().isConflict())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(roleCodes(ADMIN_A_ID)).containsExactly("PLATFORM_ADMIN");
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(auditCount(ADMIN_A_ID)).isZero();
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证有效身份与合法业务状态下流程成功，核对返回结果及持久化交互。
    void concurrentMutualDemotionAllowsOnlyOneSuccess() throws Exception {
        // 取得签发指定测试用户的合成访问令牌的结果，保存为adminAToken供后续使用。
        String adminAToken = token(ADMIN_A_ID, "admin_role_a");
        // 取得签发指定测试用户的合成访问令牌的结果，保存为adminBToken供后续使用。
        String adminBToken = token(ADMIN_B_ID, "admin_role_b");
        // 取得CyclicBarrier对象，保存为已解析的起始时间供后续使用。
        CyclicBarrier start = new CyclicBarrier(2);
        // 取得Executors经 newFixedThreadPool 处理得到的业务值，保存为executor供后续使用。
        ExecutorService executor = Executors.newFixedThreadPool(2);
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得按当前业务参数计算或拼接得到的值，保存为demoteA供后续使用。
            Future<Integer> demoteA = executor.submit(() -> {
                // 传入已解析的起始时间中的await，对应上方调用或结果构造中的参数。
                start.await();
                // 返回当前表达式确定的业务值。
                return responseStatus(replaceRoles(ADMIN_A_ID, adminBToken, "CUSTOMER"));
            });
            // 取得按当前业务参数计算或拼接得到的值，保存为demoteB供后续使用。
            Future<Integer> demoteB = executor.submit(() -> {
                // 传入已解析的起始时间中的await，对应上方调用或结果构造中的参数。
                start.await();
                // 返回当前表达式确定的业务值。
                return responseStatus(replaceRoles(ADMIN_B_ID, adminAToken, "CUSTOMER"));
            });

            // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
            assertThat(List.of(demoteA.get(), demoteB.get()))
                    // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
                    .containsExactlyInAnyOrder(200, 409);
        // 无论成功失败都释放本次处理持有的临时资源。
        } finally {
            // 传入executor中的shutdownNow，对应上方调用或结果构造中的参数。
            executor.shutdownNow();
        }

        // 断言实际值等于预期 1，核对当前场景的业务结果。
        assertThat(activePlatformAdministratorCount()).isEqualTo(1);
        // 断言实际值等于预期 1，核对当前场景的业务结果。
        assertThat(auditCount(ADMIN_A_ID) + auditCount(ADMIN_B_ID)).isEqualTo(1);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void auditWriteFailureRollsBackRolesAndSessionRevocation() throws Exception {
        // 向测试数据库插入指定状态的合成刷新会话。
        insertSession(301L, CUSTOMER_ID, "01TESTFAMILYD0000000000000", "audit-failure", "ACTIVE");
        // 查询当前业务数据。
        jdbcTemplate.execute("""
                CREATE TRIGGER test_reject_role_audit
                BEFORE INSERT ON sys_audit_log
                FOR EACH ROW
                SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test audit failure'
                """);

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(replaceRoles(CUSTOMER_ID, token(ADMIN_A_ID, "admin_role_a"),
                        // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                        "CUSTOMER_SERVICE"))
                // 核对响应头或响应内容符合本场景的公开协议。
                .andExpect(status().isInternalServerError())
                // 核对响应 JSON 字段 $.code符合本场景的公开协议。
                .andExpect(jsonPath("$.code").value("ERR-017"));

        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(roleCodes(CUSTOMER_ID)).containsExactly("CUSTOMER");
        // 断言实际值等于预期 "ACTIVE"，核对当前场景的业务结果。
        assertThat(sessionStatus(301L)).isEqualTo("ACTIVE");
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(auditCount(CUSTOMER_ID)).isZero();
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 replacingRolesWithSameSetIsIdempotent：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void replacingRolesWithSameSetIsIdempotent() throws Exception {
        // 向测试数据库插入指定状态的合成刷新会话。
        insertSession(401L, CUSTOMER_ID, "01TESTFAMILYE0000000000000", "no-change", "ACTIVE");

        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(replaceRoles(CUSTOMER_ID, token(ADMIN_A_ID, "admin_role_a"),
                        // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                        "CUSTOMER"))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.changed符合本场景的公开协议。
                .andExpect(jsonPath("$.data.changed").value(false));

        // 断言实际值等于预期 "ACTIVE"，核对当前场景的业务结果。
        assertThat(sessionStatus(401L)).isEqualTo("ACTIVE");
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(auditCount(CUSTOMER_ID)).isZero();
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 connectionLostBeforeAuditRollsBackRolesSessionsAndCacheThenRecovers：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void connectionLostBeforeAuditRollsBackRolesSessionsAndCacheThenRecovers() throws Exception {
        // 向测试数据库插入指定状态的合成刷新会话。
        insertSession(501L, CUSTOMER_ID, "01TESTFAMILYE0000000000000", "disconnect", "ACTIVE");
        // 取得签发指定测试用户的合成访问令牌的结果，保存为目标记录供后续使用。
        String target = token(CUSTOMER_ID, "role_customer_a");
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(target)))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.roles[0]").value("CUSTOMER"));
        // 取得AtomicBoolean对象，保存为armed供后续使用。
        var armed = new java.util.concurrent.atomic.AtomicBoolean(true);
        // 向上方调用传入按当前业务参数计算或拼接得到的值。
        org.mockito.Mockito.doAnswer(call -> {
            // 若armed经 compareAndSet 处理得到的业务值，进入此分支处理。
            if (armed.compareAndSet(true, false)) {
                // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
                assertThat(roleCodes(CUSTOMER_ID)).containsExactly("CUSTOMER_SERVICE");
                // 断言实际值等于预期 "REVOKED"，核对当前场景的业务结果。
                assertThat(sessionStatus(501L)).isEqualTo("REVOKED");
                // 在回调中断开当前测试事务连接，验证最终授权复核失败时整笔写入回滚。
                com.example.smartmall.test.MySqlTransactionDisconnect.killCurrentTransaction(jdbcTemplate, faultDataSource);
            }
            // 返回call中的callRealMethod。
            return call.callRealMethod();
        // 向上方调用传入ArgumentMatchers经 any 处理得到的业务值。
        }).when(faultRepository).appendRoleChangeAudit(org.mockito.ArgumentMatchers.any());
        // 取得模拟 HTTP 请求入口经 perform 处理得到的业务值，保存为HTTP 响应供后续使用。
        var response = mockMvc.perform(replaceRoles(CUSTOMER_ID, token(ADMIN_A_ID, "admin_role_a"), "CUSTOMER_SERVICE"))
                // 断言 HTTP 状态为 503 依赖不可用。
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("ERR-009"))
                // 核对响应头或响应内容符合本场景的公开协议。
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Retry-After", "1"))
                // 取得模拟请求响应，供后续提取资源 ID、令牌或检查响应内容。
                .andReturn().getResponse().getContentAsString();
        // 断言当前业务条件不成立。
        assertThat(armed).isFalse();
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(response).doesNotContain("jdbc:mysql", "smart_mall_test", "Communications link");
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(roleCodes(CUSTOMER_ID)).containsExactly("CUSTOMER");
        // 断言实际值等于预期 "ACTIVE"，核对当前场景的业务结果。
        assertThat(sessionStatus(501L)).isEqualTo("ACTIVE");
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(auditCount(CUSTOMER_ID)).isZero();
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(target)))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.roles[0]").value("CUSTOMER"));
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(replaceRoles(CUSTOMER_ID, token(ADMIN_A_ID, "admin_role_a"), "CUSTOMER_SERVICE"))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.changed").value(true));
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(replaceRoles(CUSTOMER_ID, token(ADMIN_A_ID, "admin_role_a"), "CUSTOMER_SERVICE"))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.changed").value(false));
        // 断言实际值等于预期 "REVOKED"，核对当前场景的业务结果。
        assertThat(sessionStatus(501L)).isEqualTo("REVOKED");
        // 断言实际值等于预期 1，核对当前场景的业务结果。
        assertThat(auditCount(CUSTOMER_ID)).isEqualTo(1);
        // 通过模拟 HTTP 入口发送当前场景请求，实际经过控制器参数绑定与安全检查。
        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(target)))
                // 断言 HTTP 状态为 200 成功。
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.roles[0]").value("CUSTOMER_SERVICE"));
    }

    // 替换角色集合。
    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder replaceRoles(
            // 接收用户 ID，供本方法或记录组件使用。
            long userId,
            // 接收访问令牌，供本方法或记录组件使用。
            String accessToken,
            // 接收角色编码集合，供本方法或记录组件使用。
            String... roleCodes) {
        // 取得Arrays经 stream 处理得到的业务值，保存为角色集合供后续使用。
        String roles = java.util.Arrays.stream(roleCodes)
                // 把当前元素转换为响应、业务值或视图。
                .map(role -> "\"" + role + "\"")
                // 将流结果收集为指定集合。
                .collect(java.util.stream.Collectors.joining(","));
        // 返回写入权限快照及其缓存有效期的结果。
        return put("/api/v1/admin/users/{userId}/roles", userId)
                // 写入响应头。
                .header(HttpHeaders.AUTHORIZATION, bearer(accessToken))
                // 声明响应内容类型。
                .contentType(MediaType.APPLICATION_JSON)
                // 将本场景 JSON 数据写入 HTTP 请求体。
                .content("{\"roleCodes\":[" + roles + "]}");
    }

    // responseStatus。
    private int responseStatus(
            // 声明接口请求数据，用于当前请求、记录组件或方法参数传递。
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request)
            // 声明底层数据库或密码学操作可能抛出的受检异常，交由调用方捕获处理。
            throws Exception {
        // 取得模拟 HTTP 请求入口经 perform 处理得到的业务值，保存为本次处理结果供后续使用。
        MvcResult result = mockMvc.perform(request).andReturn();
        // 返回本次处理结果经 getResponse 处理得到的业务值。
        return result.getResponse().getStatus();
    }

    // 签发指定测试用户的合成访问令牌。
    private String token(long userId, String username) {
        // 返回访问令牌签发器经 issue 处理得到的业务值。
        return accessTokenIssuer.issue(
                // 传入用户 ID、规范化用户名、List经 of 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                userId, username, List.of("JWT_CLAIM_IS_NOT_AUTHORITY")).value();
    }

    // bearer。
    private String bearer(String token) {
        // 返回约定的文本或状态常量。
        return "Bearer " + token;
    }

    // 向测试数据库插入合成用户，并配置测试所需角色关系。
    private void createUser(long userId, String username, String status) {
        // 向用户写入记录；动态值通过参数绑定传入。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, '$2a$12$test-only-unused-hash', ?, ?)
                """, userId, username, username, status);
    }

    // 建立新用户与默认角色的关联。
    private void assignRole(long userId, long roleId) {
        // 向用户角色关联写入记录；动态值通过参数绑定传入。
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id, assigned_by)
                VALUES (?, ?, NULL)
                """, userId, roleId);
    }

    // 向测试数据库插入指定状态的合成刷新会话。
    private void insertSession(
            // 接收刷新会话 ID，供本方法或记录组件使用。
            long sessionId,
            // 接收用户 ID，供本方法或记录组件使用。
            long userId,
            // 接收familyId，供本方法或记录组件使用。
            String familyId,
            // 接收tokenSeed，供本方法或记录组件使用。
            String tokenSeed,
            // 接收状态编码，供本方法或记录组件使用。
            String status) {
        // 取得LocalDateTime经 now 处理得到的业务值，保存为当前 UTC 时间供后续使用。
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        // 向刷新会话写入记录；动态值通过参数绑定传入。
        jdbcTemplate.update("""
                INSERT INTO sys_auth_session
                  (id, user_id, token_family_id, refresh_token_hash, status, expires_at, created_at)
                VALUES (?, ?, ?, UNHEX(SHA2(?, 256)), ?, ?, ?)
                """, sessionId, userId, familyId, tokenSeed, status, now.plusDays(1), now.minusMinutes(1));
    }

    // roleCodes。
    private List<String> roleCodes(long userId) {
        // 查询用户角色关联、角色；动态值通过参数绑定传入。
        return jdbcTemplate.queryForList("""
                SELECT r.role_code
                FROM sys_user_role ur
                JOIN sys_role r ON r.id = ur.role_id
                WHERE ur.user_id = ?
                ORDER BY r.role_code
                """, String.class, userId);
    }

    // sessionStatus。
    private String sessionStatus(long sessionId) {
        // 返回JDBC 数据库访问器经 queryForObject 处理得到的业务值。
        return jdbcTemplate.queryForObject(
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "SELECT status FROM sys_auth_session WHERE id = ?", String.class, sessionId);
    }

    // auditCount。
    private int auditCount(long targetUserId) {
        // 查询审计日志；动态值通过参数绑定传入。
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_audit_log
                WHERE target_type = 'SYS_USER' AND target_id = ?
                """, Integer.class, Long.toString(targetUserId));
    }

    // activePlatformAdministratorCount。
    private int activePlatformAdministratorCount() {
        // 查询用户角色关联、用户；动态值通过参数绑定传入。
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM sys_user_role ur
                JOIN sys_user u ON u.id = ur.user_id
                WHERE ur.role_id = ? AND u.status = 'ACTIVE' AND u.deleted_at IS NULL
                """, Integer.class, PLATFORM_ADMIN_ROLE_ID);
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
        // 逐项处理TEST_USER_IDS，使每条记录遵循相同业务规则。
        for (long userId : TEST_USER_IDS) {
            // 查询当前业务数据。
            jdbcTemplate.update(
                    // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                    "DELETE FROM sys_audit_log WHERE actor_user_id = ? OR target_id = ?",
                    // 传入用户 ID，对应上方调用或结果构造中的参数。
                    userId,
                    // 传入Long经 toString 处理得到的业务值，对应上方调用或结果构造中的参数。
                    Long.toString(userId));
            // 按条件删除刷新会话关联记录；动态值通过参数绑定传入。
            jdbcTemplate.update("DELETE FROM sys_auth_session WHERE user_id = ?", userId);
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
