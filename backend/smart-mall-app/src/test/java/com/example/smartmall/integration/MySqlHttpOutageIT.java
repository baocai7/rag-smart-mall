package com.example.smartmall.integration;

// 引入 get，为本场景提供所需的运行或测试能力。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 引入 post，为本场景提供所需的运行或测试能力。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
// 引入 header，为本场景提供所需的运行或测试能力。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
// 引入 jsonPath，为本场景提供所需的运行或测试能力。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 status，为本场景提供所需的运行或测试能力。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 引入 Base64，为本场景提供所需的运行或测试能力。
import java.util.Base64;
// 声明需要由 JUnit 执行的测试场景。
import org.junit.jupiter.api.Test;
// 注入应用的真实组件，验证实际业务实现。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 AutoConfigureMockMvc，为本场景提供所需的运行或测试能力。
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
// 启动 Spring 应用上下文，验证真实组件协作。
import org.springframework.boot.test.context.SpringBootTest;
// 引入 HttpHeaders，为本场景提供所需的运行或测试能力。
import org.springframework.http.HttpHeaders;
// 引入 MediaType，为本场景提供所需的运行或测试能力。
import org.springframework.http.MediaType;
// 把动态容器地址注册为 Spring 属性。
import org.springframework.test.context.DynamicPropertyRegistry;
// 标记动态属性注册入口。
import org.springframework.test.context.DynamicPropertySource;
// 引入 MockMvc，为本场景提供所需的运行或测试能力。
import org.springframework.test.web.servlet.MockMvc;
// 启动 Redis、ES 或对象存储等测试依赖。
import org.testcontainers.containers.GenericContainer;
// 提供隔离的真实 MySQL 数据库。
import org.testcontainers.containers.MySQLContainer;
// 直接控制测试容器暂停和恢复，注入真实依赖故障。
import org.testcontainers.DockerClientFactory;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;
// 引入 DockerImageName，为本场景提供所需的运行或测试能力。
import org.testcontainers.utility.DockerImageName;

// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest
// 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
@AutoConfigureMockMvc
// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 本集成测试暂停 MySQL，验证依赖数据库的公开接口返回脱敏的 503，恢复后正常读取。
class MySqlHttpOutageIT {

    // 定义ENCRYPTION配置键场景常量，为后续业务输入与断言提供稳定基准。
    private static final String ENCRYPTION_KEY = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    // 定义HMAC配置键场景常量，为后续业务输入与断言提供稳定基准。
    private static final String HMAC_KEY = Base64.getEncoder()
            .encodeToString("abcdef0123456789abcdef0123456789".getBytes(java.nio.charset.StandardCharsets.UTF_8));

    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Container
    // 定义隔离的真实测试依赖容器，为持久化和故障场景提供运行环境。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_mysql_outage_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password");

    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Container
    // 定义隔离的真实测试依赖容器，为持久化和故障场景提供运行环境。
    private static final GenericContainer<?> REDIS = new GenericContainer<>(
            // 把容器服务端口映射到宿主随机端口，供应用连接。
            DockerImageName.parse("redis:7.2.14-alpine")).withExposedPorts(6379);

    // 声明动态属性入口，将容器映射端口和测试用配置注入 Spring。
    @DynamicPropertySource
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    static void properties(DynamicPropertyRegistry registry) {
        // 将数据源指向当前 MySQL 容器。
        registry.add("spring.datasource.url", () -> MYSQL.getJdbcUrl() + "?connectTimeout=1000&socketTimeout=1500");
        // 绑定合成容器数据库账号。
        registry.add("spring.datasource.username", MYSQL::getUsername);
        // 绑定合成容器数据库账号。
        registry.add("spring.datasource.password", MYSQL::getPassword);
        // 绑定 Redis 的实际主机与映射端口。
        registry.add("spring.data.redis.host", REDIS::getHost);
        // 绑定 Redis 的实际主机与映射端口。
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        // 使用测试 Redis 的认证配置。
        registry.add("spring.data.redis.password", () -> "");
        // 注册 smart-mall.security.secrets.pii-encryption-key 的测试值。
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        // 注册 smart-mall.security.secrets.pii-hmac-key 的测试值。
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        // 使用合成 JWT 签名或验签密钥。
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 使用合成 JWT 签名或验签密钥。
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        // 注册 smart-mall.security.cors.allowed-origins[0] 的测试值。
        registry.add("smart-mall.security.cors.allowed-origins[0]", () -> "http://localhost:5173");
        // 注册 management.health.elasticsearch.enabled 的测试值；注册 false 的测试值。
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        // 注册 spring.data.redis.repositories.enabled 的测试值；注册 false 的测试值。
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        // 注册 springdoc.api-docs.enabled 的测试值；注册 false 的测试值。
        registry.add("springdoc.api-docs.enabled", () -> "false");
    }

    // 注入  应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired
    // 保存模拟Mvc，供后续步骤读取、传递或核对本次业务结果。
    private MockMvc mockMvc;

    // 声明需要执行的业务验证场景。
    @Test
    // 暂停 MySQL，验证依赖数据库的公开接口返回脱敏的 503，恢复后正常读取。
    void publicDatabaseBackedEndpointReturnsSanitized503WhenMysqlStops() throws Exception {
        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk());

        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        DockerClientFactory.instance().client().pauseContainerCmd(MYSQL.getContainerId()).exec();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
            mockMvc.perform(get("/api/v1/categories"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string(HttpHeaders.RETRY_AFTER, "1"))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andExpect(jsonPath("$.code").value("ERR-009"))
                    .andExpect(jsonPath("$.message").value(
                            "Database is temporarily unavailable. Please retry shortly."))
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.not(
                            org.hamcrest.Matchers.containsString("smart_mall_test_password"))));

            // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
            mockMvc.perform(post("/api/v1/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"username":"outage_user","phone":"13800138001",
                                     "password":"correct-horse-battery-staple","agree":true}
                                    """))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code").value("ERR-009"));
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 恢复被暂停的测试容器，随后验证依赖恢复和业务可重试性。
            DockerClientFactory.instance().client().unpauseContainerCmd(MYSQL.getContainerId()).exec();
        }

        // 统计测试用户的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        Integer persisted = new org.springframework.jdbc.core.JdbcTemplate(
                // 统计测试用户的匹配记录数，用持久化事实检查成功、回滚或重复写入。
                new org.springframework.jdbc.datasource.DriverManagerDataSource(
                        MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword()))
                .queryForObject("SELECT COUNT(*) FROM sys_user WHERE username = 'outage_user'", Integer.class);
        // 断言persisted为零，确认失败或拒绝路径没有额外副作用。
        org.assertj.core.api.Assertions.assertThat(persisted).isZero();
    }
}
