// 归入 RAG 基础设施包，承接领域接口到数据库、Redis 与外部聊天协议的适配。
package com.example.smartmall.rag.infrastructure;

// 引入 RAG 应用层端口或配置，基础设施据此实现持久化及外部调用。
import com.example.smartmall.rag.application.RagSseProperties;
// 引入 RAG 应用层端口或配置，基础设施据此实现持久化及外部调用。
import com.example.smartmall.rag.application.RagSseReplayStore;
// 引入 RAG 应用层端口或配置，基础设施据此实现持久化及外部调用。
import com.example.smartmall.rag.application.RagSseReplayWindowExpiredException;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.RagSseEvent;
// 引入 Jackson JSON 编码、树读取或严格反序列化能力。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 Jackson JSON 编码、树读取或严格反序列化能力。
import com.fasterxml.jackson.databind.ObjectReader;
// 引入 Jackson JSON 编码、树读取或严格反序列化能力。
import com.fasterxml.jackson.databind.DeserializationFeature;
// 引入时长或日期时间类型，表达过期、超时和持久化时间。
import java.time.Duration;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.ArrayList;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.List;
// 引入正则校验，限制追踪编号格式。
import java.util.regex.Pattern;
// 引入字符串 Redis 客户端，访问受限快照、回放列表或租约。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 Redis Lua 脚本封装，在服务端原子执行多步校验和更新。
import org.springframework.data.redis.core.script.DefaultRedisScript;
// 引入 Spring 组件标记，使适配器可被容器发现与注入。
import org.springframework.stereotype.Repository;

/** Redis list backed replay window with a hard event and TTL bound. */
// 注册为 Spring 数据访问适配器，参与依赖注入。
@Repository
// 把 SSE 事件保存到有长度和 TTL 上限的 Redis 列表，支持按事件游标断线回放。
public class RedisRagSseReplayStore implements RagSseReplayStore {

    // Redis 键版本前缀；并发控制使用共同哈希标签，使关联键定位一致。
    private static final String KEY_PREFIX = "smart-mall:rag:sse:v1:";
    // 限制追踪号只使用合法 ULID 字符且长度固定为 26。
    private static final Pattern ULID = Pattern.compile("[0-9A-HJKMNP-TV-Z]{26}");
    // Lua 先移除相同序列化事件再追加到列表尾部，裁剪到最大事件数并续期，返回保留事件数量。
    private static final DefaultRedisScript<Long> APPEND = new DefaultRedisScript<>("""
            redis.call('LREM', KEYS[1], 1, ARGV[1])
            redis.call('RPUSH', KEYS[1], ARGV[1])
            redis.call('LTRIM', KEYS[1], -tonumber(ARGV[2]), -1)
            redis.call('PEXPIRE', KEYS[1], ARGV[3])
            return redis.call('LLEN', KEYS[1])
            """, Long.class);

    // Redis 字符串访问入口，用于执行原子脚本及有界读取。
    private final StringRedisTemplate redis;
    // 负责缓存快照和领域对象的 JSON 转换。
    private final ObjectMapper mapper;
    // 反序列化回放事件，并以 BigDecimal 保留浮点数据精度。
    private final ObjectReader eventReader;
    // 保留本适配器所需的已校验配置。
    private final RagSseProperties properties;

    // 保存 Redis、JSON 和回放边界配置，预配置保留小数精度的事件读取器。
    public RedisRagSseReplayStore(StringRedisTemplate redis, ObjectMapper mapper,
            // properties 限制回放事件总数和窗口有效期。
            RagSseProperties properties) {
        // 保存构造参数：Redis 字符串访问入口，用于执行原子脚本及有界读取。
        this.redis = redis;
        // 保存构造参数：负责缓存快照和领域对象的 JSON 转换。
        this.mapper = mapper;
        // 回放解析时使用 BigDecimal 还原 JSON 浮点字段，避免预算等数据精度丢失。
        this.eventReader = mapper.readerFor(RagSseEvent.class).with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        // 保存构造参数：保留本适配器所需的已校验配置。
        this.properties = properties;
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 校验 traceId，序列化事件并原子追加、裁剪、续期，确认 Redis 返回合法保留数量。
    public void append(RagSseEvent event) {
        // 同时拒绝空事件与非法追踪号，确保不会写入任意缓存键。
        validateTraceId(event == null ? null : event.traceId());
        try {
            // 按事件所属追踪生成 SSE 回放键。
            String key = key(event.traceId());
            // 编码完整事件，回放时可恢复类型、ID 与载荷。
            String encoded = mapper.writeValueAsString(event);
            // Lua 在一次原子操作中去重、追加、裁剪并刷新过期时间。
            Long retained = redis.execute(APPEND, List.of(key), encoded,
                    // 绑定每个追踪允许保存的最大事件数。
                    Integer.toString(properties.replayMaxEvents()),
                    // 绑定回放窗口 TTL，以毫秒传递给 Redis。
                    Long.toString(properties.replayTtl().toMillis()));
            // 保留事件数必须介于 1 和配置上限，否则视为回放存储异常。
            if (retained == null || retained < 1 || retained > properties.replayMaxEvents()) {
                // Redis 返回的保留数量无效，拒绝把本次事件追加认定为成功。
                throw new IllegalStateException("RAG SSE replay append returned an invalid result.");
            }
        // 编码、访问或结果校验失败均按回放存储不可用处理。
        } catch (Exception exception) {
            // 统一包装回放存储错误并保留根因供内部诊断。
            throw new IllegalStateException("RAG SSE replay store is unavailable.", exception);
        }
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 有界读取 trace 对应事件，仅返回 lastEventId 之后的事件；游标丢失则报告回放窗口过期。
    public List<RagSseEvent> replayAfter(String traceId, String lastEventId) {
        // 在读取回放前验证追踪号格式。
        validateTraceId(traceId);
        try {
            // 最多读取配置允许的事件数量，避免全量无界加载。
            List<String> encoded = redis.opsForList().range(key(traceId), 0, properties.replayMaxEvents() - 1);
            // 不存在回放列表时，区分首次连接和带游标的断线重连。
            if (encoded == null || encoded.isEmpty()) {
                // 客户端持有游标但缓存已空，明确报告窗口过期。
                if (hasLastEventId(lastEventId)) throw new RagSseReplayWindowExpiredException();
                // 首次连接没有缓存事件时返回空列表。
                return List.of();
            }
            // 收集应返回给客户端的游标之后事件。
            List<RagSseEvent> events = new ArrayList<>();
            // 首次连接从头回放；重连需要先找到客户端最后事件。
            boolean found = lastEventId == null || lastEventId.isBlank();
            // 按缓存列表原顺序逐个解析事件。
            for (String value : encoded) {
                // 将缓存 JSON 还原为 SSE 领域事件，浮点值按 BigDecimal 读取。
                RagSseEvent event = eventReader.readValue(value);
                // 防止回放键中混入其他追踪事件，遇到不匹配直接失败。
                if (!traceId.equals(event.traceId())) {
                    // 缓存事件与请求追踪不一致时拒绝回放，避免跨追踪数据混入。
                    throw new IllegalStateException("RAG SSE replay event trace does not match.");
                }
                // 已越过客户端游标，当前事件需要重发。
                if (found) {
                    // 将当前事件加入回放结果，保持发送先后顺序。
                    events.add(event);
                // 找到客户端最后收到的事件，只从它之后开始收集。
                } else if (event.eventId().equals(lastEventId)) {
                    // 记录游标已定位，当前游标事件本身不重复发送。
                    found = true;
                }
            }
            // 列表非空但游标已被裁剪，同样报告回放窗口过期。
            if (!found) throw new RagSseReplayWindowExpiredException();
            // 返回不可修改的顺序回放结果。
            return List.copyOf(events);
        // 保留窗口过期的业务含义，供上层采用恢复方案。
        } catch (RagSseReplayWindowExpiredException exception) {
            // 回放窗口过期继续保留其专用异常类型。
            throw exception;
        // 其他缓存或解析失败映射为存储不可用。
        } catch (Exception exception) {
            // 对外统一说明回放依赖失败，内部保留原始异常。
            throw new IllegalStateException("RAG SSE replay store is unavailable.", exception);
        }
    }

    // 用固定回放版本前缀和已验证 traceId 构造列表键，不做归属摘要；访问归属由上层在重连前校验。
    private String key(String traceId) {
        // 拼接固定版本前缀和已验证追踪号。
        return KEY_PREFIX + traceId;
    }

    // 只接受符合 ULID 字符集合与长度的追踪编号，防止构造任意 Redis 键。
    private void validateTraceId(String traceId) {
        // 追踪 ID 必须严格符合 26 字符 ULID 规则。
        if (traceId == null || !ULID.matcher(traceId).matches()) {
            // 非法追踪号以参数错误明确拒绝。
            throw new IllegalArgumentException("traceId must be a valid ULID.");
        }
    }

    // 判断客户端是否携带有效重连游标，用于区分首次连接和窗口失效。
    private boolean hasLastEventId(String lastEventId) {
        // 非空且非空白的事件 ID 才算重连游标。
        return lastEventId != null && !lastEventId.isBlank();
    }
}
