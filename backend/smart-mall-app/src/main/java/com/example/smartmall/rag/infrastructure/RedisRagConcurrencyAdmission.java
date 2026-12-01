// 归入 RAG 基础设施包，承接领域接口到数据库、Redis 与外部聊天协议的适配。
package com.example.smartmall.rag.infrastructure;

// 引入 RAG 应用层端口或配置，基础设施据此实现持久化及外部调用。
import com.example.smartmall.rag.application.RagConcurrencyProperties;
// 引入 RAG 应用层端口或配置，基础设施据此实现持久化及外部调用。
import com.example.smartmall.rag.application.RagStreamExecutionProperties;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.RagConcurrencyAdmission;
// 引入统一业务错误，向上区分限流、状态冲突和依赖不可用。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务错误，向上区分限流、状态冲突和依赖不可用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入统一业务错误，向上区分限流、状态冲突和依赖不可用。
import com.example.smartmall.shared.error.RateLimitException;
// 引入明确的字符/字节编码工具，稳定生成摘要或解码响应。
import java.nio.ByteBuffer;
// 引入摘要能力，校验提示词完整性或生成隔离的归属指纹。
import java.security.MessageDigest;
// 引入摘要能力，校验提示词完整性或生成隔离的归属指纹。
import java.security.NoSuchAlgorithmException;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.HexFormat;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.List;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.UUID;
// 引入线程执行、调度、取消或原子状态能力，控制流式任务生命周期。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入日志接口，仅记录受控的运行事件。
import org.slf4j.Logger;
// 引入日志接口，仅记录受控的运行事件。
import org.slf4j.LoggerFactory;
// 识别存储访问故障，映射为统一依赖不可用错误。
import org.springframework.dao.DataAccessException;
// 引入字符串 Redis 客户端，访问受限快照、回放列表或租约。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 Redis Lua 脚本封装，在服务端原子执行多步校验和更新。
import org.springframework.data.redis.core.script.DefaultRedisScript;
// 引入 Spring 组件标记，使适配器可被容器发现与注入。
import org.springframework.stereotype.Component;

/** Redis-backed atomic owner/model admission with expiring, explicitly releasable leases. */
// 注册为 Spring 组件，由容器管理并注入调用方。
@Component
// 在 Redis 中同时限制归属方并发和模型总并发，使用可主动释放且自动到期的租约。
public class RedisRagConcurrencyAdmission implements RagConcurrencyAdmission {

    // 记录并发租约清理失败事件，不输出用户身份或供应商载荷。
    private static final Logger log = LoggerFactory.getLogger(RedisRagConcurrencyAdmission.class);
    // Redis 键版本前缀；并发控制使用共同哈希标签，使关联键定位一致。
    private static final String KEY_PREFIX = "smart-mall:rag:{admission}:";
    // 所有归属共同竞争的模型全局并发集合键。
    private static final String MODEL_KEY = KEY_PREFIX + "model";
    // 生成超时之外保留 30 秒宽限，给取消和显式租约释放留出时间。
    private static final long LEASE_GRACE_MILLIS = 30_000L;
    // Lua 使用服务端时间清理归属和模型两个有序集合中的到期租约；任一层满额即返回最早释放秒数，否则同时登记同一 token 并设置 TTL。
    private static final DefaultRedisScript<String> ACQUIRE_SCRIPT = new DefaultRedisScript<>("""
            local time = redis.call('TIME')
            local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)
            local leaseTtl = tonumber(ARGV[1])
            local expiresAt = now + leaseTtl
            local ownerLimit = tonumber(ARGV[2])
            local modelLimit = tonumber(ARGV[3])
            local token = ARGV[4]

            redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', now)
            redis.call('ZREMRANGEBYSCORE', KEYS[2], '-inf', now)

            local function retryAfter(key, limit)
              if redis.call('ZCARD', key) < limit then return 0 end
              local oldest = redis.call('ZRANGE', key, 0, 0, 'WITHSCORES')
              if not oldest[2] then return 1 end
              return math.max(1, math.ceil((tonumber(oldest[2]) - now) / 1000))
            end

            local ownerRetry = retryAfter(KEYS[1], ownerLimit)
            if ownerRetry > 0 then return '0:' .. tostring(ownerRetry) end
            local modelRetry = retryAfter(KEYS[2], modelLimit)
            if modelRetry > 0 then return '0:' .. tostring(modelRetry) end

            redis.call('ZADD', KEYS[1], expiresAt, token)
            redis.call('ZADD', KEYS[2], expiresAt, token)
            redis.call('PEXPIRE', KEYS[1], leaseTtl)
            redis.call('PEXPIRE', KEYS[2], leaseTtl)
            return '1:0'
            """, String.class);
    // Lua 只从归属和模型两个集合移除当前 token，集合为空时删除键；返回两侧移除数量。
    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>("""
            local ownerRemoved = redis.call('ZREM', KEYS[1], ARGV[1])
            local modelRemoved = redis.call('ZREM', KEYS[2], ARGV[1])
            if redis.call('ZCARD', KEYS[1]) == 0 then redis.call('DEL', KEYS[1]) end
            if redis.call('ZCARD', KEYS[2]) == 0 then redis.call('DEL', KEYS[2]) end
            return ownerRemoved + modelRemoved
            """, Long.class);

    // 执行 Redis 并发租约脚本。
    private final StringRedisTemplate redisTemplate;
    // 保留本适配器所需的已校验配置。
    private final RagConcurrencyProperties properties;
    // 流式任务超时加宽限期得到的租约毫秒数，防止故障连接永久占用并发。
    private final long leaseTtlMillis;

    // 保存 Redis 和并发上限配置，并依据生成超时计算故障兜底租约有效期。
    public RedisRagConcurrencyAdmission(StringRedisTemplate redisTemplate,
            // 并发配置决定两层上限，流超时配置用于计算兜底租约 TTL。
            RagConcurrencyProperties properties, RagStreamExecutionProperties streamProperties) {
        // 保存构造参数：执行 Redis 并发租约脚本。
        this.redisTemplate = redisTemplate;
        // 保存构造参数：保留本适配器所需的已校验配置。
        this.properties = properties;
        // 租约覆盖任务超时再加 30 秒清理宽限，溢出时直接报配置错误。
        this.leaseTtlMillis = Math.addExact(streamProperties.timeout().toMillis(), LEASE_GRACE_MILLIS);
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 同时申请当前归属和模型总量的并发租约，成功返回可释放凭证，超限携带重试时间。
    public Permit acquire(ConversationOwner owner) {
        // 申请并发名额必须提供明确的会话归属。
        if (owner == null) {
            // 没有明确归属时不能申请并发名额。
            throw new IllegalArgumentException("A conversation owner is required.");
        }
        // 将归属指纹拼入并发键，同一归属共享其并发限制。
        String ownerKey = KEY_PREFIX + "owner:" + fingerprint(owner);
        // 为此次申请生成唯一租约 token，避免释放其他请求的名额。
        String token = UUID.randomUUID().toString();
        // 接收 Lua 的放行标记或超限重试时长。
        String decision;
        try {
            // 原子检查归属和模型两层并发，并同时登记租约。
            decision = redisTemplate.execute(ACQUIRE_SCRIPT, List.of(ownerKey, MODEL_KEY),
                    // 绑定租约时长，并根据游客或登录用户选择不同并发上限。
                    Long.toString(leaseTtlMillis), Integer.toString(owner.isGuest()
                            // 游客和登录用户分别使用各自配置的最大流数。
                            ? properties.maxGuestStreams() : properties.maxUserStreams()),
                    // 同时绑定全局模型调用上限与本次租约标识。
                    Integer.toString(properties.maxModelCalls()), token);
        // Redis 访问失败时不能安全确定名额状态，返回依赖不可用。
        } catch (DataAccessException exception) {
            // 构造依赖不可用错误，避免 Redis 或数据损坏时继续执行受控业务。
            throw unavailable();
        }
        // 没有脚本决策结果时拒绝放行。
        if (decision == null) {
            // 构造依赖不可用错误，避免 Redis 或数据损坏时继续执行受控业务。
            throw unavailable();
        }
        // 超限结果包含最早租约到期的重试秒数。
        if (decision.startsWith("0:")) {
            try {
                // 将 Lua 提供的等待时长转换为对外限流异常。
                throw new RateLimitException(Long.parseLong(decision.substring(2)));
            // 脚本等待时长不是合法数字时按存储依赖故障处理。
            } catch (NumberFormatException exception) {
                // 构造依赖不可用错误，避免 Redis 或数据损坏时继续执行受控业务。
                throw unavailable();
            }
        }
        // 只认明确的成功标记，拒绝任何未知脚本响应。
        if (!"1:0".equals(decision)) {
            // 构造依赖不可用错误，避免 Redis 或数据损坏时继续执行受控业务。
            throw unavailable();
        }
        // 把租约键与 token 封装成可关闭凭证，交给生成流程在完成时释放。
        return new RedisPermit(ownerKey, token);
    }

    // 为用户或游客生成不同域的 SHA-256 指纹，避免缓存键泄露原始身份并防止类型碰撞。
    private String fingerprint(ConversationOwner owner) {
        try {
            // 创建 SHA-256 摘要器，不直接把用户 ID 或游客证明放入 Redis 键。
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            // 游客分支使用不同类型前缀，并写入已有游客哈希。
            if (owner.isGuest()) {
                // 写入游客域标记，防止与同字节内容的用户身份碰撞。
                digest.update((byte) 'g');
                // 将游客证明摘要纳入归属指纹。
                digest.update(owner.guestKeyHash());
            // 登录用户分支使用用户类型前缀和固定长度 ID。
            } else {
                // 写入登录用户域标记。
                digest.update((byte) 'u');
                // 用固定长度二进制编码用户 ID，确保指纹构造无歧义。
                digest.update(ByteBuffer.allocate(Long.BYTES).putLong(owner.userId()).array());
            }
            // 将最终摘要转为十六进制，形成稳定且不直接暴露身份的键后缀。
            return HexFormat.of().formatHex(digest.digest());
        // SHA-256 为必需能力，环境缺失时立即报告基础能力错误。
        } catch (NoSuchAlgorithmException exception) {
            // SHA-256 缺失属于运行环境错误，保留原始异常便于诊断。
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    // 构造依赖不可用错误，避免 Redis 或数据损坏时继续执行受控业务。
    private ApiException unavailable() {
        // 把 Redis 准入控制失败映射为 DEPENDENCY_UNAVAILABLE。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                // 只暴露准入暂不可用，不泄露 Redis 原始异常。
                "RAG admission control is temporarily unavailable.");
    }

    // 保存一次申请的归属键和唯一 token，负责幂等释放租约。
    private final class RedisPermit implements Permit {
        // 该凭证对应归属方的 Redis 租约集合键。
        private final String ownerKey;
        // 当前并发租约的唯一标识，释放时仅移除此租约。
        private final String token;
        // 原子标记凭证已释放，保证重复关闭不会再次触发清理。
        private final AtomicBoolean closed = new AtomicBoolean();

        // 把本次实际申请使用的归属键和 token 绑定到关闭凭证。
        private RedisPermit(String ownerKey, String token) {
            // 保存构造参数：该凭证对应归属方的 Redis 租约集合键。
            this.ownerKey = ownerKey;
            // 保存构造参数：当前并发租约的唯一标识，释放时仅移除此租约。
            this.token = token;
        }

        // 实现领域或应用层约定的适配方法。
        @Override
        // 幂等释放当前凭证的两个租约；临时清除中断标志后执行 Redis 清理并恢复标志。
        public void close() {
            // 只有首次关闭凭证的线程执行释放，后续调用直接返回。
            if (!closed.compareAndSet(false, true)) {
                // 已被其他调用关闭时直接结束，不重复释放。
                return;
            }
            // Cancellation interrupts the generation worker. Lettuce refuses a synchronous
            // command on an already interrupted thread, so preserve the flag around cleanup.
            // 记录并清除线程中断标志，避免同步 Redis 驱动因已中断而拒绝清理。
            boolean interrupted = Thread.interrupted();
            try {
                // 只移除本凭证 token 对应的归属与模型名额。
                redisTemplate.execute(RELEASE_SCRIPT, List.of(ownerKey, MODEL_KEY), token);
            // Redis 访问失败时不能安全确定名额状态，返回依赖不可用。
            } catch (DataAccessException exception) {
                // The bounded lease expires even when explicit release cannot reach Redis.
                // 清理失败仅记录不含身份的事件，残余租约由 TTL 自动失效。
                log.warn("event=rag_admission_release_failed");
            // 无论 Redis 释放是否成功，都恢复进入清理前的线程状态。
            } finally {
                // 恢复进入清理前的中断状态，继续保持调用链取消语义。
                if (interrupted) Thread.currentThread().interrupt();
            }
        }
    }
}
