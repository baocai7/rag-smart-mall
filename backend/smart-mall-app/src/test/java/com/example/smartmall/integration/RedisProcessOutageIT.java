// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入 com.example.smartmall.auth.domain.AuthorizationSnapshot，用于本场景的依赖装配。
import com.example.smartmall.auth.domain.AuthorizationSnapshot;
// 引入 com.example.smartmall.auth.domain.LoginPolicy，用于本场景的依赖装配。
import com.example.smartmall.auth.domain.LoginPolicy;
// 引入文件及基础设施端口相关类型，供当前集成场景装配与验证。
import com.example.smartmall.auth.infrastructure.RbacProperties;
// 引入文件及基础设施端口相关类型，供当前集成场景装配与验证。
import com.example.smartmall.auth.infrastructure.RedisLoginRateLimiter;
// 引入文件及基础设施端口相关类型，供当前集成场景装配与验证。
import com.example.smartmall.auth.infrastructure.RedisRbacCache;
// 引入业务错误码与可判定异常相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.error.ApiException;
// 引入业务错误码与可判定异常相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.error.ErrorCode;
// 引入订单、支付及库存生命周期相关类型，供当前集成场景装配与验证。
import com.example.smartmall.trade.domain.CheckoutPreviewSnapshot;
// 引入订单、支付及库存生命周期相关类型，供当前集成场景装配与验证。
import com.example.smartmall.trade.infrastructure.RedisCheckoutPreviewStore;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 Java 金额的精确十进制表示工具。
import java.math.BigDecimal;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Duration;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Instant;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.List;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.Set;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.Test;
// 引入 Spring Redis 数据操作与连接支持。
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
// 引入 Spring Redis 数据操作与连接支持。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.GenericContainer;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.wait.strategy.Wait;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.utility.DockerImageName;

// 验证Redis 进程故障时的认证和结算策略的集成行为。
class RedisProcessOutageIT {

    // 将下面的方法注册为独立测试用例。
    @Test
    // 停止 Redis 进程，验证认证和结算按各自明确的故障策略响应。
    void authAndCheckoutPoliciesRemainExplicitWhenRedisProcessStops() {
        // 固定 MySQL 测试镜像版本，保持数据库约束行为可重复。
        try (GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7.2.14-alpine"))
                // 将容器服务端口映射到宿主随机端口。
                .withExposedPorts(6379)
                // 等待容器实际服务健康或端口就绪后再运行用例。
                .waitingFor(Wait.forListeningPort())) {
            // 启动本地合成服务或独立测试工作进程。
            redis.start();
            // 为指定 Redis 容器创建字符串模板，独立控制故障与正常连接。
            var primary = template(redis);
            // 保存 hasher，供后续测试步骤使用。
            var hasher = (com.example.smartmall.auth.domain.SensitiveValueHasher)
                    // 把合成文本按 UTF-8 编码为传输或摘要计算所需字节。
                    value -> value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            // 创建 RedisLoginRateLimiter，在真实 Redis 上验证原子状态与有效期。
            var limiter = new RedisLoginRateLimiter(primary, hasher,
                    // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                    new LoginPolicy(5, Duration.ofMinutes(10), Duration.ofMinutes(15),
                            // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                            10, 5, Duration.ofMinutes(1)));
            // 创建 RedisRbacCache，在真实 Redis 上验证原子状态与有效期。
            var cache = new RedisRbacCache(primary, new ObjectMapper(), new RbacProperties(Duration.ofMinutes(5)));
            // 创建 JSON 编解码器。
            var objectMapper = new ObjectMapper().findAndRegisterModules();
            // 创建 RedisCheckoutPreviewStore，在真实 Redis 上验证原子状态与有效期。
            var checkout = new RedisCheckoutPreviewStore(primary, objectMapper);
            // 构造用户当前角色与权限快照，供授权依赖对照验证。
            var authorization = new AuthorizationSnapshot(42, "synthetic", Set.of("CUSTOMER"), Set.of("order:read"));
            // 构造 CheckoutPreviewSnapshot 测试对象，并传入本场景需要的参数。
            var preview = new CheckoutPreviewSnapshot(42, 7, Instant.EPOCH, List.of(),
                    // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, Instant.EPOCH, Instant.EPOCH.plusSeconds(300));

            // 记录当前业务事实。
            cache.put(authorization);
            // 断言 cache.find(42)包含 authorization。
            assertThat(cache.find(42)).contains(authorization);
            // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
            checkout.save("synthetic-token", preview, Duration.ofMinutes(5));
            // 断言 checkout.find("synthetic-token")包含 preview。
            assertThat(checkout.find("synthetic-token")).contains(preview);
            // 调用实际限流检查，验证窗口容量与故障时的拒绝策略。
            limiter.checkAllowed("127.0.0.1", "synthetic-user");

            // 停止本用例创建的服务或故障进程。
            redis.stop();
            // 断言 cache.find(42)为空集合或空值。
            assertThat(cache.find(42)).isEmpty(); // RBAC cache is a performance cache; repository remains authoritative.
            // 调用实际限流检查，验证窗口容量与故障时的拒绝策略。
            assertThatThrownBy(() -> limiter.checkAllowed("127.0.0.1", "synthetic-user"))
                    // 选取上一行选定的业务结果作为断言对象，后续检查其值、状态或可见性。
                    .isInstanceOf(ApiException.class)
                    // 选取((ApiException) error).errorCode()作为断言对象，后续检查其值、状态或可见性。
                    .satisfies(error -> assertThat(((ApiException) error).errorCode())
                            // 断言 上一行选定的业务结果等于 ErrorCode.DEPENDENCY_UNAVAILABLE)。
                            .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
            // 验证该故障路径被拒绝，后续继续核对异常类型或错误码。
            assertThatThrownBy(() -> checkout.find("synthetic-token"))
                    // 选取上一行选定的业务结果作为断言对象，后续检查其值、状态或可见性。
                    .isInstanceOf(ApiException.class)
                    // 选取((ApiException) error).errorCode()作为断言对象，后续检查其值、状态或可见性。
                    .satisfies(error -> assertThat(((ApiException) error).errorCode())
                            // 断言 上一行选定的业务结果等于 ErrorCode.DEPENDENCY_UNAVAILABLE)。
                            .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
            // 验证该故障路径被拒绝，后续继续核对异常类型或错误码。
            assertThatThrownBy(() -> checkout.save("synthetic-token", preview, Duration.ofMinutes(5)))
                    // 选取上一行选定的业务结果作为断言对象，后续检查其值、状态或可见性。
                    .isInstanceOf(ApiException.class)
                    // 选取((ApiException) error).errorCode()作为断言对象，后续检查其值、状态或可见性。
                    .satisfies(error -> assertThat(((ApiException) error).errorCode())
                            // 断言 上一行选定的业务结果等于 ErrorCode.DEPENDENCY_UNAVAILABLE)。
                            .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));

            // 启动本地合成服务或独立测试工作进程。
            redis.start();
            // 为指定 Redis 容器创建字符串模板，独立控制故障与正常连接。
            var recovered = template(redis);
            // 断言 recovered.hasKey("synthetic-token")为假。
            assertThat(recovered.hasKey("synthetic-token")).isFalse();
            // 创建 RedisCheckoutPreviewStore，在真实 Redis 上验证原子状态与有效期。
            var recoveredCheckout = new RedisCheckoutPreviewStore(recovered, objectMapper);
            // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
            recoveredCheckout.save("synthetic-token", preview, Duration.ofMinutes(5));
            // 断言 recoveredCheckout.find("synthetic-token")包含 preview。
            assertThat(recoveredCheckout.find("synthetic-token")).contains(preview);
            // 销毁 Redis 连接工厂并释放底层连接。
            ((LettuceConnectionFactory) recovered.getConnectionFactory()).destroy();
            // 销毁 Redis 连接工厂并释放底层连接。
            ((LettuceConnectionFactory) primary.getConnectionFactory()).destroy();
        }
    }

    // 为指定 Redis 容器创建字符串模板，独立控制故障与正常连接。
    // 参数 redis：需要建立连接的测试 Redis 容器。
    private StringRedisTemplate template(GenericContainer<?> redis) {
        // 创建到真实测试 Redis 的连接工厂。
        var factory = new LettuceConnectionFactory(redis.getHost(), redis.getMappedPort(6379));
        // 初始化客户端组件所需的连接与序列化配置。
        factory.afterPropertiesSet();
        // 创建用于验证缓存、租约和回放的 Redis 操作模板。
        var template = new StringRedisTemplate(factory);
        // 初始化客户端组件所需的连接与序列化配置。
        template.afterPropertiesSet();
        // 返回选中的提示词模板或测试 Redis 模板，供场景后续操作或断言复用。
        return template;
    }
}
