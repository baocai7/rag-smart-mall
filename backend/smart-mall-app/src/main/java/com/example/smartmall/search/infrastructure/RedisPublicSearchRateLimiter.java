// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入ClientAddressFingerprintService，提供当前搜索实现需要的ClientAddressFingerprintService类型契约。
import com.example.smartmall.auth.application.ClientAddressFingerprintService;
// 引入ProductSearchUnavailableException，用于商品搜索不可用的固定异常，公开接口据此返回503而非假装零结果。
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
// 引入PublicSearchRateLimiter，用于匿名商品搜索的客户端准入限流端口。
import com.example.smartmall.search.domain.PublicSearchRateLimiter;
// 引入RateLimitException，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.RateLimitException;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入DataAccessException，识别数据库访问或唯一约束故障并映射业务错误。
import org.springframework.dao.DataAccessException;
// 引入StringRedisTemplate，执行Redis原子计数脚本。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入DefaultRedisScript，执行Redis原子计数脚本。
import org.springframework.data.redis.core.script.DefaultRedisScript;
// 引入Component，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Component;

/** Redis-backed fixed-window limiter; the raw client address never becomes a Redis key. */
// 注册为Spring组件，供搜索用例复用。
@Component
// 通过原子Lua脚本执行固定窗口计数，Redis键使用客户端地址指纹，窗口耗尽时返回重试等待秒数。
public class RedisPublicSearchRateLimiter implements PublicSearchRateLimiter {
    // 公开搜索限流Redis键的用途前缀，后面只拼接地址指纹。
    private static final String KEY_PREFIX = "smart-mall:rate:public-search:";
    // 原子执行固定窗口限流：无TTL时初始化，超限返回剩余毫秒，计数异常返回-1，允许时递增并返回0。
    private static final DefaultRedisScript<Long> SCRIPT = new DefaultRedisScript<>("""
            local ttl = redis.call('PTTL', KEYS[1])
            if ttl < 0 then
              redis.call('SET', KEYS[1], 1, 'PX', ARGV[1])
              return 0
            end
            local current = tonumber(redis.call('GET', KEYS[1]))
            if not current or current < 1 then
              return -1
            end
            if current >= tonumber(ARGV[2]) then
              return math.max(1, ttl)
            end
            redis.call('INCR', KEYS[1])
            return 0
            """, Long.class);

    // 保存Redis原子脚本执行接口，由当前对象后续步骤读取。
    private final StringRedisTemplate redisTemplate;
    // 保存当前功能配置，由当前对象后续步骤读取。
    private final PublicProductSearchProperties properties;
    // 保存查询或地址脱敏指纹服务，由当前对象后续步骤读取。
    private final ClientAddressFingerprintService fingerprints;

    // 注入RedisPublicSearchRateLimiter所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public RedisPublicSearchRateLimiter(StringRedisTemplate redisTemplate,
            // 声明或传递properties（当前功能配置）、fingerprints（查询或地址脱敏指纹服务），保持调用参数与当前业务范围一致。
            PublicProductSearchProperties properties, ClientAddressFingerprintService fingerprints) {
        // 保存Redis原子脚本执行接口，供该对象后续业务步骤使用。
        this.redisTemplate = redisTemplate;
        // 保存当前功能配置，供该对象后续业务步骤使用。
        this.properties = properties;
        // 保存查询或地址脱敏指纹服务，供该对象后续业务步骤使用。
        this.fingerprints = fingerprints;
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 以客户端地址指纹参与固定窗口限流，超限抛出带等待秒数的错误。
    public void checkAllowed(String clientAddress) {
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (clientAddress == null || clientAddress.isBlank()) {
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new ProductSearchUnavailableException();
        }
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 取得限流窗口剩余等待毫秒数：在事务外执行已领取任务，定时续租并监控最长运行时间，结束时停止心跳。
            Long retryAfterMillis = redisTemplate.execute(SCRIPT,
                    List.of(KEY_PREFIX + fingerprints.forPublicSearch(clientAddress)),
                    // 传递限流窗口长度，用于当前结果组装或下一步核验。
                    Long.toString(properties.rateWindow().toMillis()),
                    // 传递每窗口最大请求数，用于当前结果组装或下一步核验。
                    Integer.toString(properties.rateMaxRequests()));
            // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
            if (retryAfterMillis == null || retryAfterMillis < 0) {
                // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
                throw unavailable();
            }
            // 核验限流窗口剩余等待毫秒数之间的约束，条件不满足时按当前分支拒绝或处理。
            if (retryAfterMillis > 0) {
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new RateLimitException(Math.max(1, (retryAfterMillis + 999) / 1000));
            }
        // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
        } catch (RateLimitException exception) {
            // 保留已经分类的异常供外层处理，避免将不同失败阶段错误地当作成功或降级。
            throw exception;
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        } catch (DataAccessException exception) {
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw unavailable();
        }
    }

    // 构造当前依赖不可用的固定异常，避免透传内部存储或网络信息。
    private ProductSearchUnavailableException unavailable() {
        // 返回商品搜索不可用的固定异常对象。
        return new ProductSearchUnavailableException();
    }
}
