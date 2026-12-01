// 归入 RAG 基础设施包，承接领域接口到数据库、Redis 与外部聊天协议的适配。
package com.example.smartmall.rag.infrastructure;

// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.*;
// 引入统一业务错误，向上区分限流、状态冲突和依赖不可用。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务错误，向上区分限流、状态冲突和依赖不可用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 Jackson JSON 编码、树读取或严格反序列化能力。
import com.fasterxml.jackson.core.JsonParser;
// 引入 Jackson JSON 编码、树读取或严格反序列化能力。
import com.fasterxml.jackson.databind.*;
// 引入时长或日期时间类型，表达过期、超时和持久化时间。
import java.time.Duration;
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

/** Two-key Lua commits server-owned proposals and state together on the configured standalone Redis. */
// 注册为 Spring 数据访问适配器，参与依赖注入。
@Repository
// 使用 Lua 同时校验导购状态与服务端提案，保证预览、确认及提案消费的一致性。
public class RedisGuideProposalStore implements GuideProposalStore {
    // Lua 核验当前状态 JSON 与期望修订；首次签发可初始化空状态。提案 TTL 不超过现存状态剩余 TTL 且最多三分钟，返回实际毫秒数，0 表示冲突，-1 表示损坏。
    private static final DefaultRedisScript<Long> ISSUE = new DefaultRedisScript<>("""
            local raw=redis.call('GET',KEYS[1])
            local ttl=tonumber(ARGV[4])
            if raw then
              local ok,state=pcall(cjson.decode,raw)
              if not ok or type(state)~='table' or type(state.revision)~='string' then return -1 end
              if state.revision~=ARGV[1] then return 0 end
              local remaining=redis.call('PTTL',KEYS[1])
              if remaining<=0 then return -1 end
              ttl=math.min(ttl,remaining)
            elseif ARGV[1]~='' then return 0
            else redis.call('SET',KEYS[1],ARGV[2],'PX',ARGV[4]) end
            ttl=math.min(ttl,180000)
            redis.call('SET',KEYS[2],ARGV[3],'PX',ttl)
            return ttl
            """, Long.class);
    // Lua 读取提案原文并同时检查 TTL；空串表示缺失，感叹号表示无有效 TTL。
    private static final DefaultRedisScript<String> READ = new DefaultRedisScript<>("""
            local raw=redis.call('GET',KEYS[1])
            if not raw then return '' end
            if redis.call('PTTL',KEYS[1])<=0 then return '!' end
            return raw
            """, String.class);
    // Lua 同时比较提案原文和状态修订，确认两个键均有 TTL，再原子写新状态与已消费提案；保留提案原剩余有效期。
    private static final DefaultRedisScript<Long> APPLY = new DefaultRedisScript<>("""
            local proposal=redis.call('GET',KEYS[2])
            if not proposal or proposal~=ARGV[2] then return 0 end
            local remaining=redis.call('PTTL',KEYS[2])
            if remaining<=0 then return -1 end
            local raw=redis.call('GET',KEYS[1])
            if not raw then return 0 end
            local ok,state=pcall(cjson.decode,raw)
            if not ok or type(state)~='table' or type(state.revision)~='string' then return -1 end
            if state.revision~=ARGV[1] then return 0 end
            if redis.call('PTTL',KEYS[1])<=0 then return -1 end
            redis.call('SET',KEYS[1],ARGV[3],'PX',ARGV[5])
            redis.call('SET',KEYS[2],ARGV[4],'PX',remaining)
            return 1
            """, Long.class);
    // Redis 字符串访问入口，用于执行原子脚本及有界读取。
    private final StringRedisTemplate redis;
    // 用于严格解析或编码导购快照的 Jackson 映射器。
    private final ObjectMapper json;
    // 预先配置严格校验的导购提案 JSON 读取器。
    private final ObjectReader reader;
    // 保存 Redis 与 JSON 依赖，并预配置拒绝重复、未知字段及尾随数据的提案读取器。
    public RedisGuideProposalStore(StringRedisTemplate redis, ObjectMapper json) {
        // 保存构造参数：Redis 字符串访问入口，用于执行原子脚本及有界读取；用于严格解析或编码导购快照的 Jackson 映射器。
        this.redis=redis; this.json=json;
        // 预配置提案读取器，首先拒绝 JSON 重复字段。
        this.reader=json.readerFor(GuideProposal.class).with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                // 提案不能包含未定义字段或尾随 JSON 文档。
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }
    // 为当前导购状态生成绑定修订号的服务端提案，并限制其有效期。
    @Override public Issued issue(long id, ConversationOwner owner, GuideStateSnapshot current, GuideSlots slots,
            // stamp 绑定商品目录指纹，promptId/版本记录提案来源，ttl 控制缓存有效期。
            String stamp, long promptId, int promptVersion, Duration ttl) {
        // 普通模型提案保留提示词版本 ID 和版本号，交给统一签发实现。
        return issue(id,owner,current,slots,stamp,Long.valueOf(promptId),Integer.valueOf(promptVersion),null,ttl);
    }
    // 为显式槽位编辑创建提案，记录 EXPLICIT_SLOT_EDIT 来源而不绑定模型提示词版本。
    @Override public Issued issueExplicit(long id,ConversationOwner owner,GuideStateSnapshot current,GuideSlots slots,String stamp,Duration ttl){
        // 显式编辑不绑定提示词版本，以固定来源标记交给统一签发。
        return issue(id,owner,current,slots,stamp,null,null,"EXPLICIT_SLOT_EDIT",ttl);
    }
    // 为当前导购状态生成绑定修订号的服务端提案，并限制其有效期。
    private Issued issue(long id,ConversationOwner owner,GuideStateSnapshot current,GuideSlots slots,String stamp,Long promptId,Integer promptVersion,String source,Duration ttl){
        // 在写缓存之前检查有效期，禁止零、负值或超过一小时。
        validateTtl(ttl);
        // 已有状态直接作为基准；首次提案建立零轮次空槽位和新修订号。
        var base=current.initialized()?current:new GuideStateSnapshot(UUID.randomUUID().toString(),0,GuideSlots.empty(),true);
        // 生成唯一提案 token，绑定基准修订、槽位、商品目录指纹与来源信息。
        var proposal=new GuideProposal(UUID.randomUUID().toString(),base.revision(),slots,stamp,promptId,promptVersion,null,source);
        try {
            // 原子核验当前修订并签发提案；首次调用必要时同时初始化状态。
            Long result=redis.execute(ISSUE,keys(id,owner),current.revision()==null?"":current.revision(),encode(base),encode(proposal),Long.toString(ttl.toMillis()));
            // 脚本报告修订或提案不匹配，向调用方返回状态冲突。
            if (Long.valueOf(0).equals(result)) throw conflict();
            // 签发结果必须是正的有效期毫秒数，其他值表示依赖或缓存异常。
            if (result==null || result<1) throw unavailable();
            // 返回服务端提案及 Lua 实际采用的有效期，可能短于请求值。
            return new Issued(proposal,result);
        // 保留明确的业务异常，其余 Redis 或 JSON 故障统一映射为依赖不可用。
        } catch (ApiException ex) { throw ex; } catch (Exception ex) { throw unavailable(); }
    }
    // 从会话归属隔离的缓存键读取服务端提案，并校验请求 token 与缓存 token 完全匹配。
    @Override public GuideProposal read(long id, ConversationOwner owner, String token) {
        // 提案 token 必须是规范 UUID，否则直接返回参数校验失败。
        if (!GuideProposal.uuid(token)) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid proposal token.");
        try {
            // 从当前会话和归属隔离的提案键读取未过期 JSON。
            String raw=redis.execute(READ,List.of(keys(id,owner).get(1)));
            // 无响应、TTL 异常标记或超大内容都视为缓存依赖不可用。
            if (raw==null || raw.equals("!") || raw.length()>16000) throw unavailable();
            // 空串代表提案不存在或已到期，返回资源不存在。
            if (raw.isEmpty()) throw missing();
            // 严格反序列化缓存提案，拒绝重复、未知字段与多余数据。
            GuideProposal proposal=reader.readValue(raw);
            // 缓存 token 必须与请求 token 一致，防止误用被替换的预览。
            if (!proposal.token().equals(token)) throw missing();
            // 返回归属、token 和结构均通过核验的服务端提案。
            return proposal;
        // 保留明确的业务异常，其余 Redis 或 JSON 故障统一映射为依赖不可用。
        } catch (ApiException ex) { throw ex; } catch (Exception ex) { throw unavailable(); }
    }
    // 校验提案未消费且基准修订号一致，原子写入新槽位并记录提案已应用结果。
    @Override public GuideStateSnapshot apply(long id, ConversationOwner owner, GuideProposal proposal,
            // 当前快照提供比较修订和轮次，ttl 控制确认后的状态有效期。
            GuideStateSnapshot current, Duration ttl) {
        // 在写缓存之前检查有效期，禁止零、负值或超过一小时。
        validateTtl(ttl);
        // 已消费提案或基准修订已变化不能重复确认。
        if (proposal.appliedState()!=null || !proposal.expectedRevision().equals(current.revision())) throw conflict();
        // 确认提案只替换槽位并换新修订号，保持当前导购轮次。
        var next=new GuideStateSnapshot(UUID.randomUUID().toString(),current.guideRound(),proposal.slots(),true);
        // 保留提案原始身份与来源，附上应用后的状态以记录已消费结果。
        var consumed=new GuideProposal(proposal.token(),proposal.expectedRevision(),proposal.slots(),proposal.catalogFingerprint(),
                // 已消费提案仍保留模型版本、来源和实际应用状态，供后续核验。
                proposal.promptVersionId(),proposal.promptVersion(),next,proposal.proposalSource());
        try {
            // Lua 原子比较提案原文与修订号，同时写入新状态及已消费提案。
            Long result=redis.execute(APPLY,keys(id,owner),current.revision(),encode(proposal),encode(next),encode(consumed),Long.toString(ttl.toMillis()));
            // 脚本报告修订或提案不匹配，向调用方返回状态冲突。
            if (Long.valueOf(0).equals(result)) throw conflict();
            // 仅返回码 1 表示成功，空值或其他错误码按依赖不可用处理。
            if (!Long.valueOf(1).equals(result)) throw unavailable();
            // 返回刚成功写入缓存的新导购状态。
            return next;
        // 保留明确的业务异常，其余 Redis 或 JSON 故障统一映射为依赖不可用。
        } catch (ApiException ex) { throw ex; } catch (Exception ex) { throw unavailable(); }
    }
    // 从会话和归属生成状态键及对应提案键，保证同一归属使用相同隔离方式。
    private List<String> keys(long id,ConversationOwner owner) {
        // 沿用状态存储的会话和归属哈希键规则。
        String state=RedisGuideStateStore.key(id,owner);
        // 同时返回状态键和对应提案键，供双键 Lua 原子操作。
        return List.of(state,state.replace(":guide:v1:",":guide-proposal:v1:"));
    }
    // 序列化缓存对象并限制为 16000 字符，超限按依赖不可用处理。
    private String encode(Object value) throws com.fasterxml.jackson.core.JsonProcessingException {
        // JSON 编码后立即检查 16000 字符边界，再返回受限缓存值。
        String raw=json.writeValueAsString(value); if(raw.length()>16000) throw unavailable(); return raw;
    }
    // 有效期必须大于零且不超过一小时，防止无期限或异常长的缓存状态。
    private void validateTtl(Duration ttl) { if(ttl==null || ttl.toMillis()<1 || ttl.compareTo(Duration.ofHours(1))>0) throw new IllegalArgumentException("Invalid proposal TTL."); }
    // 构造状态冲突错误，要求调用方重新获取状态或预览。
    private ApiException conflict() { return new ApiException(ErrorCode.STATE_CONFLICT,"Guide proposal or state changed; create a new preview."); }
    // 构造提案不存在或已过期错误。
    private ApiException missing() { return new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Guide proposal was not found or has expired."); }
    // 构造依赖不可用错误，避免 Redis 或数据损坏时继续执行受控业务。
    private ApiException unavailable() { return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Guide confirmation is temporarily unavailable."); }
}
