// 声明登录 IP 与账号限流所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 LoginPolicy：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.LoginPolicy;
// 引入 LoginRateLimiter：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.LoginRateLimiter;
// 引入 SensitiveValueHasher：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveValueHasher;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 RateLimitException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.RateLimitException;
// 引入 Duration：处理业务时间、时区及有效期。
import java.time.Duration;
// 引入 HexFormat：使用集合、可选值、编码及文本工具。
import java.util.HexFormat;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 DataAccessException：识别数据库访问失败与约束冲突。
import org.springframework.dao.DataAccessException;
// 引入 StringRedisTemplate：访问 Redis 缓存或执行原子脚本。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 DefaultRedisScript：访问 Redis 缓存或执行原子脚本。
import org.springframework.data.redis.core.script.DefaultRedisScript;
// 引入 Component：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Component;

// 注册可注入的基础设施或后台任务组件。
@Component
// 登录限流：分别以客户端地址和登录账号的摘要构造计数键，由 Lua 原子递增并设置窗口 TTL，超限时返回重试秒数。
public class RedisLoginRateLimiter implements LoginRateLimiter {

    // 约定 KEY_PREFIX：当前用途在 Redis 中的键前缀。
    private static final String KEY_PREFIX = "smart-mall:rate:login:";
    // Redis Lua 脚本原子累加计数；首次计数设置窗口过期时间，超额时返回剩余 TTL。
    private static final DefaultRedisScript<Long> INCREMENT_SCRIPT = new DefaultRedisScript<>("""
            local current = redis.call('INCR', KEYS[1])
            if current == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            local ttl = redis.call('PTTL', KEYS[1])
            if current > tonumber(ARGV[2]) then
              return ttl
            end
            return 0
            """, Long.class);

    // 声明Redis 字符串访问器依赖，由构造器注入后供业务使用。
    private final StringRedisTemplate redisTemplate;
    // 声明敏感值摘要组件依赖，由构造器注入后供业务使用。
    private final SensitiveValueHasher hasher;
    // 声明当前策略依赖，由构造器注入后供业务使用。
    private final LoginPolicy policy;

    // 通过构造器接收登录 IP 与账号限流所需依赖，并保存供后续业务调用。
    public RedisLoginRateLimiter(
            // 接收Redis 字符串访问器，供本方法或记录组件使用。
            StringRedisTemplate redisTemplate,
            // 接收敏感值摘要组件，供本方法或记录组件使用。
            SensitiveValueHasher hasher,
            // 接收当前策略，供本方法或记录组件使用。
            LoginPolicy policy) {
        // 保存Redis 字符串访问器依赖或配置，供实例方法复用。
        this.redisTemplate = redisTemplate;
        // 保存敏感值摘要组件依赖或配置，供实例方法复用。
        this.hasher = hasher;
        // 保存当前策略依赖或配置，供实例方法复用。
        this.policy = policy;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 分别检查客户端地址与账号在当前登录窗口内的尝试次数。
    public void checkAllowed(String clientAddress, String normalizedAccount) {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 针对当前 IP 或账号摘要键执行窗口计数，并在超限时拒绝本次登录。
            check(KEY_PREFIX + "ip:" + digest("login-ip", clientAddress),
                    // 传入当前策略中的单个 IP 的尝试次数上限、当前策略中的登录限流计数窗口，按上方方法或记录构造器的参数顺序绑定。
                    policy.ipMaxAttempts(), policy.rateWindow());
            // 针对当前 IP 或账号摘要键执行窗口计数，并在超限时拒绝本次登录。
            check(KEY_PREFIX + "account:" + digest("login-account", normalizedAccount),
                    // 传入当前策略中的单个账号的尝试次数上限、当前策略中的登录限流计数窗口，按上方方法或记录构造器的参数顺序绑定。
                    policy.accountMaxAttempts(), policy.rateWindow());
        // 保留已确定的业务异常和错误码，交给上层统一处理。
        } catch (RateLimitException exception) {
            // 保持原异常向上抛出，避免把真实失败伪装成成功或其他错误。
            throw exception;
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException exception) {
            // 抛出 ApiException，阻止无效数据或失败状态继续处理。
            throw new ApiException(
                    // 传入依赖不可用错误，对应上方调用或结果构造中的参数。
                    ErrorCode.DEPENDENCY_UNAVAILABLE,
                    // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                    "Authentication service is temporarily unavailable.");
        }
    }

    // 按当前配置检查入口是否允许调用。
    private void check(String key, int maximumAttempts, Duration window) {
        // 取得Redis 字符串访问器经 execute 处理得到的业务值，保存为限流窗口剩余毫秒数供后续使用。
        Long retryAfterMillis = redisTemplate.execute(
                // 向上方调用传入INCREMENT_SCRIPT。
                INCREMENT_SCRIPT,
                // 传入List经 of 处理得到的业务值，对应上方调用或结果构造中的参数。
                List.of(key),
                // 传入Long经 toString 处理得到的业务值，对应上方调用或结果构造中的参数。
                Long.toString(window.toMillis()),
                // 传入Integer经 toString 处理得到的业务值，对应上方调用或结果构造中的参数。
                Integer.toString(maximumAttempts));
        // 若限流窗口剩余毫秒数为空，进入此分支处理。
        if (retryAfterMillis == null) {
            // 抛出 ApiException，阻止无效数据或失败状态继续处理。
            throw new ApiException(
                    // 传入依赖不可用错误，对应上方调用或结果构造中的参数。
                    ErrorCode.DEPENDENCY_UNAVAILABLE,
                    // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                    "Authentication service is temporarily unavailable.");
        }
        // 若当前数据与业务边界比较所得的判定，进入此分支处理。
        if (retryAfterMillis > 0) {
            // 抛出 RateLimitException，阻止无效数据或失败状态继续处理。
            throw new RateLimitException(Math.max(1, (retryAfterMillis + 999) / 1000));
        }
    }

    // 对带用途前缀的账号或地址计算 HMAC 摘要，并转为十六进制 Redis 键片段。
    private String digest(String purpose, String value) {
        // 返回带用途隔离的敏感值摘要。
        return HexFormat.of().formatHex(hasher.hash(purpose + ":" + value));
    }
}
