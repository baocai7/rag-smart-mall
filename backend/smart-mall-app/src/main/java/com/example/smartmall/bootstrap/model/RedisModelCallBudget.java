// 声明 com.example.smartmall.bootstrap.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.bootstrap.model;

// 引入 ApiException，用于项目内模块类型。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，用于项目内模块类型。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 RateLimitException，用于项目内模块类型。
import com.example.smartmall.shared.error.RateLimitException;
// 引入 ModelCallBudget，用于项目内模块类型。
import com.example.smartmall.shared.model.ModelCallBudget;
// 引入 ModelCallBudgetSnapshot，用于项目内模块类型。
import com.example.smartmall.shared.model.ModelCallBudgetSnapshot;
// 引入 ModelCallBudgetStatusPort，用于项目内模块类型。
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
// 引入 ModelCallBudgetLimits，用于项目内模块类型。
import com.example.smartmall.shared.model.ModelCallBudgetLimits;
// 引入 ModelCallBudgetLimitsProvider，用于项目内模块类型。
import com.example.smartmall.shared.model.ModelCallBudgetLimitsProvider;
// 引入 Instant，用于时间表示与可替换时钟。
import java.time.Instant;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 Objects，用于集合、空值包装或通用工具。
import java.util.Objects;
// 引入 DataAccessException，用于Spring 框架组件与集成接口。
import org.springframework.dao.DataAccessException;
// 引入 StringRedisTemplate，用于Spring 框架组件与集成接口。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 DefaultRedisScript，用于Spring 框架组件与集成接口。
import org.springframework.data.redis.core.script.DefaultRedisScript;
// 引入 Component，用于Spring 框架组件与集成接口。
import org.springframework.stereotype.Component;

/** Shared by all app instances. UTC days and expiry use Redis TIME to avoid JVM clock skew. */
// 将当前类型注册为 Spring 管理的组件。
@Component
// 通过 Redis Lua 脚本原子扣减模型日调用额度；使用 Redis 时间划分 UTC 日期，供多个应用实例共享计数。
public class RedisModelCallBudget implements ModelCallBudget, com.example.smartmall.shared.model.ModelCallBudgetStatusPort {
    // 定义 PREFIX 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final String PREFIX = "smart-mall:model:{daily-budget}:";
    // 定义 CONSUME 常量，供当前实现统一引用；具体取值见初始化表达式。
    // 下方 Lua 文本在 Redis 服务端执行，文本本身属于运行数据，注释放在字符串外。
    // 脚本用 Redis TIME 计算 UTC 日编号，读取该日计数，并拒绝负数、非整数或未来日期等异常状态。
    // 额度扣减脚本在未超限时原子写入新计数并设置到期时间；快照脚本只返回时间、日编号和已用次数。
    private static final DefaultRedisScript<Long> CONSUME = new DefaultRedisScript<>("""
            local now = tonumber(redis.call('TIME')[1])
            local day = math.floor(now / 86400)
            local nextDay = (day + 1) * 86400
            local storedDay = redis.call('HGET', KEYS[1], 'day')
            local used = 0
            if storedDay then
              local stored = tonumber(storedDay)
              if not stored or stored < 0 or stored ~= math.floor(stored) or stored > day then return -1 end
              if stored == day then
                used = tonumber(redis.call('HGET', KEYS[1], 'used'))
                if not used or used < 0 or used ~= math.floor(used) then return -1 end
              end
            end
            if used >= tonumber(ARGV[1]) then return math.max(1, nextDay - now) end
            redis.call('HSET', KEYS[1], 'day', day, 'used', used + 1)
            redis.call('EXPIREAT', KEYS[1], nextDay + 86400)
            return 0
            """, Long.class);
    // 定义 SNAPSHOT 常量，供当前实现统一引用；具体取值见初始化表达式。
    // 下方 Lua 文本在 Redis 服务端执行，文本本身属于运行数据，注释放在字符串外。
    // 脚本用 Redis TIME 计算 UTC 日编号，读取该日计数，并拒绝负数、非整数或未来日期等异常状态。
    // 额度扣减脚本在未超限时原子写入新计数并设置到期时间；快照脚本只返回时间、日编号和已用次数。
    private static final DefaultRedisScript<String> SNAPSHOT = new DefaultRedisScript<>("""
            local now = tonumber(redis.call('TIME')[1])
            local day = math.floor(now / 86400)
            local storedDay = redis.call('HGET', KEYS[1], 'day')
            local used = 0
            if storedDay then
              local stored = tonumber(storedDay)
              if not stored or stored < 0 or stored ~= math.floor(stored) or stored > day then return false end
              if stored == day then
                used = tonumber(redis.call('HGET', KEYS[1], 'used'))
                if not used or used < 0 or used ~= math.floor(used) then return false end
              end
            end
            return tostring(now) .. ':' .. tostring(day) .. ':' .. tostring(used)
            """, String.class);
    // 保存redis（StringRedisTemplate）；由构造器或依赖注入提供。
    private final StringRedisTemplate redis;
    // 保存额度配置（ModelCallBudgetLimitsProvider）；由构造器或依赖注入提供。
    private final ModelCallBudgetLimitsProvider limits;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public RedisModelCallBudget(StringRedisTemplate redis, ModelCallBudgetProperties properties) {
        // 通过 `this(redis, () -> new ModelCallBudgetLimits(properties.chatCalls(), properties.embeddingCalls()))` 完成当前依赖调用或数据转换。
        this(redis, () -> new ModelCallBudgetLimits(properties.chatCalls(), properties.embeddingCalls()));
    }

    // 指定 Spring 使用此构造器注入依赖。
    @org.springframework.beans.factory.annotation.Autowired
    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public RedisModelCallBudget(StringRedisTemplate redis, ModelCallBudgetLimitsProvider limits) {
        // 保存redis，供当前对象后续方法使用。
        this.redis = redis;
        // 保存额度配置，供当前对象后续方法使用。
        this.limits = limits;
    }

    // 实现或覆盖父类型约定的方法，签名由编译器检查。
    @Override
    // 读取当前额度，在 Redis 原子脚本中扣减；脚本返回正数时按剩余日秒数限流，异常计数或访问失败时拒绝调用。
    public void consume(Kind kind) {
        // 要求明确指定聊天或向量模型类型，不能对未知类型扣减额度。
        Objects.requireNonNull(kind, "kind");
        // 计算当前值（ModelCallBudgetLimits）：`limits.current()`。
        ModelCallBudgetLimits current = limits.current();
        // 声明重试等待秒数（Long），稍后根据实际执行结果赋值。
        Long retryAfter;
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 在 Redis 中执行预定义 Lua 脚本，使本次读取或额度扣减在服务端原子完成。
            retryAfter = redis.execute(CONSUME, List.of(PREFIX + kind.name()),
                    // 通过 `Integer.toString(kind == Kind.CHAT ? current.chatCalls() : current.embeddingCalls()))` 完成当前依赖调用或数据转换。
                    Integer.toString(kind == Kind.CHAT ? current.chatCalls() : current.embeddingCalls()));
        // 捕获 DataAccessException exception，进入下方统一转换或资源处理逻辑。
        } catch (DataAccessException exception) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw unavailable();
        }
        // 脚本没有结果、返回异常标记或等待时间超过一天时，按依赖不可用拒绝调用。
        if (retryAfter == null || retryAfter < 0 || retryAfter > 86400) throw unavailable();
        // 正数代表当天额度已耗尽，以距 UTC 次日的秒数生成限流异常。
        if (retryAfter > 0) throw new RateLimitException(retryAfter);
    }

    // 读取聊天和向量额度的当日使用量，要求两次读取属于同一 UTC 日，并计算下一日重置时刻。
    public ModelCallBudgetSnapshot snapshot() {
        // 计算当前值（ModelCallBudgetLimits）：`limits.current()`。
        ModelCallBudgetLimits current = limits.current();
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 计算chat（long[]）：`readCounter(PREFIX + Kind.CHAT.name())`。
            long[] chat = readCounter(PREFIX + Kind.CHAT.name());
            // 计算向量（long[]）：`readCounter(PREFIX + Kind.EMBEDDING.name())`。
            long[] embedding = readCounter(PREFIX + Kind.EMBEDDING.name());
            // 两次脚本读取若跨越 UTC 日期边界，则拒绝合并为不一致快照。
            if (chat[1] != embedding[1]) throw new IllegalStateException("Budget day changed during snapshot.");
            // 创建并返回 ModelCallBudgetSnapshot 结果，字段值由当前表达式给出。
            return new ModelCallBudgetSnapshot(current.chatCalls(), Math.toIntExact(chat[2]),
                    // 读取向量模型日额度，用于当前调用的参数或返回值。
                    current.embeddingCalls(), Math.toIntExact(embedding[2]),
                    // 通过 `Instant.ofEpochSecond(Math.multiplyExact(chat[1] + 1, 86400)))` 完成当前依赖调用或数据转换。
                    Instant.ofEpochSecond(Math.multiplyExact(chat[1] + 1, 86400)));
        // 捕获 DataAccessException | ArithmeticException | IllegalStateException exception，进入下方统一转换或资源处理逻辑。
        } catch (DataAccessException | ArithmeticException | IllegalStateException exception) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw unavailable();
        }
    }

    // 读取 Redis 时间、UTC 日编号和已用次数，校验三段数据合法且属于同一天。
    private long[] readCounter(String key) {
        // 执行 Redis 脚本，将服务端结果保存到值。
        String value = redis.execute(SNAPSHOT, List.of(key));
        // 脚本返回空值代表无法取得有效计数，不使用零值假装可用。
        if (value == null) throw new IllegalStateException("Budget counter is unavailable.");
        // 按冒号拆出服务端时间、UTC 日编号和已用计数，并保留空字段用于校验。
        String[] fields = value.split(":", -1);
        // 快照必须严格包含三段字段，否则视为状态损坏。
        if (fields.length != 3) throw new IllegalStateException("Budget counter is malformed.");
        // 解析 Redis TIME 返回的当前秒数。
        long now = Long.parseLong(fields[0]);
        // 解析 UTC 日编号，用于校验日期和计算重置时刻。
        long day = Long.parseLong(fields[1]);
        // 解析该模型类型在当天的已用调用次数。
        long used = Long.parseLong(fields[2]);
        // 检查 `now < 0 || day < 0 || used < 0 || used > Integer.MAX_VALUE || day != now / 86400`；条件满足时拒绝当前输入或状态。
        if (now < 0 || day < 0 || used < 0 || used > Integer.MAX_VALUE
                // 将当前条件作为另一种可接受情况：day != now / 86400) throw new IllegalStateException("Budget counter is invalid.")。
                || day != now / 86400) throw new IllegalStateException("Budget counter is invalid.");
        // 依次返回服务端秒数、UTC 日编号、已用次数，供快照组装使用。
        return new long[] {now, day, used};
    }

    // 生成依赖暂不可用的统一异常，避免把底层连接信息返回给调用方。
    private ApiException unavailable() {
        // 创建并返回 ApiException 结果，字段值由当前表达式给出。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "Model call budget control is temporarily unavailable.");
    }
}
