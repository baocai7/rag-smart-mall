// 归入 RAG 基础设施包，承接领域接口到数据库、Redis 与外部聊天协议的适配。
package com.example.smartmall.rag.infrastructure;

// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.*;
// 引入统一业务错误，向上区分限流、状态冲突和依赖不可用。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务错误，向上区分限流、状态冲突和依赖不可用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 Jackson JSON 编码、树读取或严格反序列化能力。
import com.fasterxml.jackson.databind.DeserializationFeature;
// 引入 Jackson JSON 编码、树读取或严格反序列化能力。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入明确的字符/字节编码工具，稳定生成摘要或解码响应。
import java.nio.ByteBuffer;
// 引入摘要能力，校验提示词完整性或生成隔离的归属指纹。
import java.security.MessageDigest;
// 引入时长或日期时间类型，表达过期、超时和持久化时间。
import java.time.Duration;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.HexFormat;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.List;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.UUID;
// 引入字符串 Redis 客户端，访问受限快照、回放列表或租约。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 Redis Lua 脚本封装，在服务端原子执行多步校验和更新。
import org.springframework.data.redis.core.script.DefaultRedisScript;
// 引入 Spring 组件标记，使适配器可被容器发现与注入。
import org.springframework.stereotype.Repository;

// 注册为 Spring 数据访问适配器，参与依赖注入。
@Repository
// 以会话和归属隔离缓存导购槽位，使用修订号比较更新并投影已提交轮次。
public class RedisGuideStateStore implements GuideStateStore {
    // Lua 原子读取状态并检查 TTL；缺失返回空串，无有效期返回感叹号，避免把异常持久键当有效状态。
    private static final DefaultRedisScript<String> READ=new DefaultRedisScript<>("""
            local raw=redis.call('GET',KEYS[1])
            if not raw then return '' end
            if redis.call('PTTL',KEYS[1])<=0 then return '!' end
            return raw
            """,String.class);
    // Lua 解析现存状态并比较 revision，仅在期望匹配或允许初始化时写入新快照及 TTL；0 表示冲突，-1 表示旧数据损坏。
    private static final DefaultRedisScript<Long> WRITE=new DefaultRedisScript<>("""
            local raw=redis.call('GET',KEYS[1])
            if raw then
              local ok,value=pcall(cjson.decode,raw)
              if not ok or type(value)~='table' or type(value.revision)~='string' then return -1 end
              if value.revision~=ARGV[1] then return 0 end
            elseif ARGV[1]~='' then return 0 end
            redis.call('SET',KEYS[1],ARGV[2],'PX',ARGV[3])
            return 1
            """,Long.class);
    // Lua 幂等投影已提交轮次；相同新修订返回 2，成功替换旧修订返回 1，状态被替代返回 0，损坏/TTL 异常返回 -1。
    private static final DefaultRedisScript<Long> PROJECT=new DefaultRedisScript<>("""
            local raw=redis.call('GET',KEYS[1])
            if not raw then return 0 end
            if redis.call('PTTL',KEYS[1])<=0 then return -1 end
            local ok,value=pcall(cjson.decode,raw)
            if not ok or type(value)~='table' or type(value.revision)~='string' then return -1 end
            if value.revision==ARGV[2] then return 2 end
            if value.revision~=ARGV[1] then return 0 end
            redis.call('SET',KEYS[1],ARGV[3],'PX',ARGV[4])
            return 1
            """,Long.class);
    // Redis 字符串访问入口，用于执行原子脚本及有界读取。
    private final StringRedisTemplate redis;
    // 负责缓存快照和领域对象的 JSON 转换。
    private final ObjectMapper mapper;
    // 保存 Redis 与 JSON 依赖，用于原子比较更新及状态快照转换。
    public RedisGuideStateStore(StringRedisTemplate redis,ObjectMapper mapper){this.redis=redis;this.mapper=mapper;}
    // 读取并校验持久化或缓存中的快照，拒绝损坏结构和与上下文不一致的数据。
    @Override public GuideStateSnapshot read(long id,ConversationOwner owner){
        // 按会话 ID 和归属生成隔离状态键。
        String key=key(id,owner);
        try {
            // Lua 同时读取值并检查 TTL，区分缺失与无到期时间的异常状态。
            String encoded=redis.execute(READ,List.of(key));
            // 没有脚本返回值表示依赖异常，不能当作状态不存在。
            if (encoded==null) throw unavailable();
            // 空返回串代表状态键不存在，返回未初始化状态。
            if (encoded.isEmpty()) return GuideStateSnapshot.missing();
            // 拒绝超长状态和 TTL 异常标记，避免解析损坏缓存。
            if (encoded.length()>16000 || encoded.equals("!")) throw unavailable();
            // 只接受 GuideStateSnapshot 定义字段，读取缓存状态。
            var state=mapper.readerFor(GuideStateSnapshot.class).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    // 把通过大小检查的 JSON 反序列化为导购快照。
                    .readValue(encoded);
            // 只有正确类型且已初始化的快照才视为有效缓存。
            if (!(state instanceof GuideStateSnapshot snapshot) || !snapshot.initialized()) throw unavailable();
            // 返回通过缓存边界和领域校验的导购状态。
            return snapshot;
        // 缓存访问、JSON 解析或快照校验异常统一返回依赖不可用。
        } catch (Exception ex) { throw unavailable(); }
    }
    // 比较期望修订号后写入带新 UUID 的导购状态；并发修改返回状态冲突。
    @Override public GuideStateSnapshot compareAndSet(long id,ConversationOwner owner,String expectedRevision,
            // expectedRevision 用于 CAS；slots、round 和 ttl 描述下一修订内容。
            GuideSlots slots,int round,Duration ttl){
        // 按会话 ID 和归属生成隔离状态键。
        String key=key(id,owner);
        // 写入导购状态必须指定大于零且不超过一小时的 TTL。
        if (ttl==null || ttl.toMillis()<1 || ttl.compareTo(Duration.ofHours(1))>0) throw new IllegalArgumentException("Invalid guide state TTL.");
        // 按调用方给定轮次与槽位创建新修订快照。
        var next=new GuideStateSnapshot(UUID.randomUUID().toString(),round,slots,true);
        try {
            // 将下一修订完整编码为缓存 JSON。
            String encoded=mapper.writeValueAsString(next);
            // 待写入状态的 JSON 不得超过 16000 字符，保证与读取边界一致。
            if (encoded.length()>16000) throw unavailable();
            // 以期望修订作比较更新，空期望修订只允许初始化缺失状态。
            Long result=redis.execute(WRITE,List.of(key),expectedRevision==null?"":expectedRevision,encoded,Long.toString(ttl.toMillis()));
            // 检测到修订已变化时返回 STATE_CONFLICT，要求调用方读取最新状态。
            if (Long.valueOf(0).equals(result)) throw new ApiException(ErrorCode.STATE_CONFLICT,"Guide state changed; read the current revision.");
            // 仅返回码 1 表示成功，空值或其他错误码按依赖不可用处理。
            if (!Long.valueOf(1).equals(result)) throw unavailable();
            // 返回刚成功写入缓存的新导购状态。
            return next;
        // 保留明确的业务异常，其余 Redis 或 JSON 故障统一映射为依赖不可用。
        } catch (ApiException ex) { throw ex; } catch (Exception ex) { throw unavailable(); }
    }
    // 将 MySQL 已提交轮次幂等投影到 Redis；旧版本已被替换时报告 SUPERSEDED。
    @Override public GuideTurnCommit.ProjectionStatus projectCommitted(long id,ConversationOwner owner,
            // 基准修订限定投影前状态，next 是数据库已提交快照，ttl 限制缓存生存时间。
            String baseRevision,GuideStateSnapshot next,Duration ttl){
        // 投影要求合法基准修订、已初始化的新轮次以及受限有效期。
        if (!GuideProposal.uuid(baseRevision) || next==null || !next.initialized() || next.guideRound()<1
                // 新旧修订不能相同，且 TTL 必须处于有效范围。
                || baseRevision.equals(next.revision()) || ttl==null || ttl.toMillis()<1 || ttl.compareTo(Duration.ofHours(1))>0) {
            // 已提交投影参数违反修订、轮次或有效期约束时直接拒绝。
            throw new IllegalArgumentException("Invalid committed guide projection.");
        }
        // Fully validate the bounded cache value before Lua inspects its revision.
        // 先严格校验现存缓存对象，再允许脚本只按修订号做快速判断。
        var current=read(id,owner);
        // 缓存已过期或缺失说明提交不再能覆盖现状，返回已被替代。
        if (!current.initialized()) return GuideTurnCommit.ProjectionStatus.SUPERSEDED;
        // 基准仍匹配时必须只推进一轮，且保持原槽位不变。
        if (baseRevision.equals(current.revision()) && (next.guideRound()!=current.guideRound()+1
                // 用规范化预算比较确认投影没有改变已准入的槽位。
                || !canonical(next.guideSlots()).equals(canonical(current.guideSlots())))) throw unavailable();
        try {
            // 原子处理旧修订、新修订与重复投影，写入已提交快照及 TTL。
            var result=redis.execute(PROJECT,List.of(key(id,owner)),baseRevision,next.revision(),
                    // 把已提交快照编码为 JSON，并绑定其有效期毫秒数。
                    mapper.writeValueAsString(next),Long.toString(ttl.toMillis()));
            // 基准已被其他轮次替换，当前提交标记为 SUPERSEDED。
            if (Long.valueOf(0).equals(result)) return GuideTurnCommit.ProjectionStatus.SUPERSEDED;
            // 脚本已成功投影新修订，标记为 APPLIED。
            if (Long.valueOf(1).equals(result)) return GuideTurnCommit.ProjectionStatus.APPLIED;
            // 缓存已有相同新修订，进入幂等重试的完整内容核验。
            if (Long.valueOf(2).equals(result)) {
                // Compare decoded values, not JSON field ordering/decimal formatting across processes or MySQL.
                // 重新严格读取已应用状态，避免仅凭修订号认定内容正确。
                var applied=read(id,owner);
                // 重放投影必须同时匹配修订号、轮次与规范化槽位。
                if (!next.revision().equals(applied.revision()) || next.guideRound()!=applied.guideRound()
                        // 槽位内容不一致说明幂等结果不可信，按依赖不可用处理。
                        || !canonical(next.guideSlots()).equals(canonical(applied.guideSlots()))) throw unavailable();
                // 确认已应用快照与提交内容相同，幂等返回成功。
                return GuideTurnCommit.ProjectionStatus.APPLIED;
            }
            // 构造依赖不可用错误，避免 Redis 或数据损坏时继续执行受控业务。
            throw unavailable();
        // 保留明确的业务异常，其余 Redis 或 JSON 故障统一映射为依赖不可用。
        } catch (ApiException ex) { throw ex; } catch (Exception ex) { throw unavailable(); }
    }
    // 去除预算小数末尾的零，使跨进程序列化后的槽位数值可按业务值比较。
    private GuideSlots canonical(GuideSlots slots) {
        // 重建槽位并规范化预算下限，保留分类、场景及其他约束。
        return new GuideSlots(slots.categoryId(),slots.budgetMin()==null?null:slots.budgetMin().stripTrailingZeros(),
                // 同样规范化预算上限，其余筛选条件原样保留。
                slots.budgetMax()==null?null:slots.budgetMax().stripTrailingZeros(),slots.scenario(),slots.specs(),slots.excludeBrands(),slots.onlyInStock());
    }
    // 将归属类型和用户 ID 或游客哈希做 SHA-256，与会话 ID 一起组成隔离缓存键。
    static String key(long id,ConversationOwner owner){
        // 状态缓存键必须有合法会话与归属，防止跨会话或匿名空归属访问。
        if (id<=0 || owner==null) throw new IllegalArgumentException("Guide state requires a session and owner.");
        try {
            // 先写入用户/游客类型字节，确保两类身份摘要空间分离。
            var digest=MessageDigest.getInstance("SHA-256");digest.update((byte)(owner.isGuest()?'g':'u'));
            // 游客使用其哈希证明，用户使用固定八字节用户 ID 参与摘要。
            digest.update(owner.isGuest()?owner.guestKeyHash():ByteBuffer.allocate(8).putLong(owner.userId()).array());
            // 返回带版本前缀、会话 ID 和归属摘要的缓存键。
            return "smart-mall:rag:guide:v1:"+id+":"+HexFormat.of().formatHex(digest.digest());
        // 缺少 SHA-256 时无法安全生成归属键，立即报告必需能力缺失。
        }catch(java.security.NoSuchAlgorithmException ex){throw new IllegalStateException("SHA-256 is required.");}
    }
    // 构造依赖不可用错误，避免 Redis 或数据损坏时继续执行受控业务。
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Guide state is temporarily unavailable.");}
}
