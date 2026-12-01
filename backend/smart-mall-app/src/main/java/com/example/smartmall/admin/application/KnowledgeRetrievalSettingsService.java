// 声明知识检索阈值与召回数量配置所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.application;

// 引入 KnowledgeRetrievalSettingsRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.KnowledgeRetrievalSettingsRepository;
// 引入 Version：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.KnowledgeRetrievalSettingsRepository.Version;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 KnowledgeRetrievalSettings：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.KnowledgeRetrievalSettings;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 TraceContext：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.trace.TraceContext;
// 引入 TraceIdGenerator：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 JsonParser：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.core.JsonParser;
// 引入 *：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.*;
// 引入 Instant：处理业务时间、时区及有效期。
import java.time.Instant;
// 引入 *：使用集合、可选值、编码及文本工具。
import java.util.*;
// 引入 DataAccessException：识别数据库访问失败与约束冲突。
import org.springframework.dao.DataAccessException;
// 引入 DuplicateKeyException：识别数据库访问失败与约束冲突。
import org.springframework.dao.DuplicateKeyException;
// 引入 Service：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Service;
// 引入 *：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.*;

// 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
@Service
// 知识检索阈值与召回数量配置：编排业务校验、授权检查与依赖调用。
public class KnowledgeRetrievalSettingsService {
    // 约定 JSON：复用严格 JSON 读取器，拒绝重复字段、额外尾随数据或不合类型的值。
    private static final ObjectReader JSON = new ObjectMapper().readerFor(JsonNode.class)
            // 启用此 JSON 读取选项，严格约束数值精度、重复键或尾随内容。
            .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            // 启用此 JSON 读取选项，严格约束数值精度、重复键或尾随内容。
            .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            // 启用此 JSON 读取选项，严格约束数值精度、重复键或尾随内容。
            .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    // 声明知识检索阈值与召回数量配置数据仓储依赖，由构造器注入后供业务使用。
    private final KnowledgeRetrievalSettingsRepository repository;
    // 声明部署时提供的默认配置依赖，由构造器注入后供业务使用。
    private final KnowledgeRetrievalSettings defaults;
    // 声明当前请求身份提供器依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider principals;
    // 声明链路标识生成器依赖，由构造器注入后供业务使用。
    private final TraceIdGenerator traceIds;

    // 通过构造器接收知识检索阈值与召回数量配置所需依赖，并保存供后续业务调用。
    public KnowledgeRetrievalSettingsService(KnowledgeRetrievalSettingsRepository repository, KnowledgeRetrievalSettings defaults,
            // 接收当前请求身份提供器、链路标识生成器，供本方法或记录组件使用。
            CurrentPrincipalProvider principals, TraceIdGenerator traceIds) {
        // 保存知识检索阈值与召回数量配置数据仓储、部署时提供的默认配置、当前请求身份提供器、链路标识生成器依赖或配置，供实例方法复用。
        this.repository=repository; this.defaults=defaults; this.principals=principals; this.traceIds=traceIds;
    }

    // 声明只读事务，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(readOnly=true, propagation=Propagation.REQUIRES_NEW, isolation=Isolation.READ_COMMITTED, timeout=5)
    // 读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源。
    public KnowledgeRetrievalSettings current() {
        // 尝试读取并解析有效配置，失败时按后续异常分支转换业务错误。
        try { return decodeCurrent(observe()); }
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        catch (DataAccessException ex) { throw unavailable(); }
    }

    // 声明只读事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(readOnly=true, isolation=Isolation.READ_COMMITTED, timeout=5)
    // 读取知识检索阈值与召回数量配置并组织返回快照。
    public Snapshot read() {
        // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为通过授权的操作者 ID供后续使用。
        long actor=authorize();
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得读取当前配置；无新版记录时同时读取兼容的旧配置键集合的结果，保存为首次读到的配置或记录供后续使用。
            var observed=observe();
            // 取得校验生效版本并转成类型化配置；无配置时才使用允许的默认来源的结果，保存为当前生效配置供后续使用。
            var active=effective(observed);
            // 取得按映射、过滤或排序规则处理后的集合，保存为配置历史列表供后续使用。
            var history=repository.history().stream().map(this::entry).toList();
            // 取得Snapshot对象，保存为本次读取结果快照供后续使用。
            var snapshot=new Snapshot(active,defaults,history);
            // 取得读取当前配置；无新版记录时同时读取兼容的旧配置键集合的结果，保存为复读得到的最新记录供后续使用。
            var latest=observe();
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 若前后两次配置观察结果不同，存在并发变更，立即返回或拒绝继续处理。
            if(!observed.equals(latest))throw conflict();
            // 返回本次读取结果快照。
            return snapshot;
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException ex) { throw unavailable(); }
    }

    // 声明事务边界，使用读已提交隔离，限制事务执行时长。
    @Transactional(isolation=Isolation.READ_COMMITTED, timeout=5)
    // 检查预期版本，发布知识检索阈值与召回数量配置并记录变更审计。
    public Effective publish(int expectedVersion, KnowledgeRetrievalSettings limits) {
        // 若预期版本或输入配置不满足发布约束，立即返回或拒绝继续处理。
        if(expectedVersion<0 || expectedVersion==Integer.MAX_VALUE || limits==null) throw invalid();
        // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为通过授权的操作者 ID供后续使用。
        long actor=authorize();
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得校验生效版本并转成类型化配置；无配置时才使用允许的默认来源的结果，保存为发布前的有效配置供后续使用。
            var previous=effective(observe());
            // 若实际版本不匹配调用方预期，或条件更新已被其他请求抢先完成，立即返回或拒绝继续处理。
            if(previous.version()!=expectedVersion) throw conflict();
            // 若实际版本不匹配调用方预期，或条件更新已被其他请求抢先完成，立即返回或拒绝继续处理。
            if(expectedVersion>0 && !repository.retire(expectedVersion)) throw conflict();
            // 取得计算后续配置版本号的结果，保存为版本号供后续使用。
            int version=repository.nextVersion();
            // 若数值不在当前业务支持范围内，立即返回或拒绝继续处理。
            if(version<1) throw unavailable();
            // 取得持久化新的配置版本并返回记录的结果，保存为新插入的版本记录供后续使用。
            var inserted=repository.insert(version,json(limits),actor);
            // 取得Observed对象，保存为本次处理结果供后续使用。
            var result=effective(new Observed(Optional.of(inserted),List.of()));
            // 持久化本次操作的审计信息。
            repository.audit(actor,TraceContext.currentTraceId().orElseGet(traceIds::next),inserted.id(),
                    // 传入将类型化配置序列化为只包含约定字段的 JSON的结果、将类型化配置序列化为只包含约定字段的 JSON的结果，按上方方法或记录构造器的参数顺序绑定。
                    json(previous.limits()),json(result.limits()));
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 返回本次处理结果。
            return result;
        // 将唯一约束竞争转换为状态冲突，避免并发发布被误报为内部错误。
        } catch (DuplicateKeyException ex) { throw conflict(); }
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        catch (DataAccessException ex) { throw unavailable(); }
    }

    // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
    private long authorize() {
        // 取得当前请求的有效认证主体，保存为通过授权的操作者 ID供后续使用。
        long actor=principals.current().filter(p->p.userId()>0)
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 若数据库实时授权检查未通过，立即返回或拒绝继续处理。
            if(!repository.mayManage(actor)) throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform configuration permission is required.");
            // 返回通过授权的操作者 ID。
            return actor;
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException ex) { throw unavailable(); }
    }
    // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
    private void recheck(long actor) {
        // 若身份与最初授权的操作者不一致，立即返回或拒绝继续处理。
        if(authorize()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform configuration permission is required.");
    }
    // 以不可变记录承载知识检索阈值与召回数量配置的 Observed，供层间传递或形成快照。
    record Observed(Optional<Version> active, List<KnowledgeRetrievalSettingsRepository.LegacyValue> legacy) {
        // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
        Observed { legacy=List.copyOf(legacy); }
    }
    // 读取当前配置；无新版记录时同时读取兼容的旧配置键集合。
    Observed observe() {
        // 取得读取当前生效的配置版本的结果，保存为当前生效配置供后续使用。
        var active=repository.active();
        // 构造并返回Observed对象，字段按下方实参组织。
        return new Observed(active,active.isPresent()?List.of():repository.legacy());
    }
    // 将观察到的配置解析为运行时有效值。
    KnowledgeRetrievalSettings decodeCurrent(Observed observed) { return effective(observed).limits(); }
    // 校验生效版本并转成类型化配置；无配置时才使用允许的默认来源。
    private Effective effective(Observed observed) {
        // 若集合或可选结果是否为空的判定，进入此分支处理。
        if(observed.active().isEmpty()) {
            // 若集合或可选结果是否为空的判定，立即返回或拒绝继续处理。
            if(observed.legacy().isEmpty())return new Effective(0,"DEPLOYMENT_DEFAULT",defaults,null);
            // 取得按键聚合的映射，保存为待聚合的数据供后续使用。
            var values=new HashMap<String,JsonNode>();
            // 逐项处理首次读到的配置或记录中的兼容旧配置键列表，使每条记录遵循相同业务规则。
            for(var row:observed.legacy()) {
                // 若记录状态不满足当前操作要求，立即返回或拒绝继续处理。
                if(row.version()<1 || !"ACTIVE".equals(row.status()) || row.effectiveAt()==null || row.sensitive())throw unavailable();
                // 取得单条查询结果经 valueJson 处理得到的业务值，保存为解析中的数值或 JSON 节点供后续使用。
                JsonNode n=read(row.valueJson());
                // 若数据长度、数量或结构不符合当前约束，立即返回或拒绝继续处理。
                if(n.size()!=1 || !n.has("value") || values.put(row.key(),n.get("value"))!=null)throw unavailable();
            }
            // 若待聚合的数据经 keySet 处理得到的业务值，立即返回或拒绝继续处理。
            if(!values.keySet().equals(Set.of("rag.similarity_threshold","rag.bm25_top_k","rag.knn_top_k")))throw unavailable();
            // 构造并返回Effective对象，字段按下方实参组织。
            return new Effective(0,"LEGACY_ACTIVE_KEY_SET",typed(values.get("rag.similarity_threshold"),values.get("rag.bm25_top_k"),values.get("rag.knn_top_k")),null);
        }
        // 取得首次读到的配置或记录经 active 处理得到的业务值，保存为v供后续使用。
        var v=observed.active().get();
        // 若记录状态不满足当前操作要求，立即返回或拒绝继续处理。
        if(v.version()<1 || !"ACTIVE".equals(v.status()) || v.effectiveAt()==null)throw unavailable();
        // 构造并返回Effective对象，字段按下方实参组织。
        return new Effective(v.version(),"DATABASE_ACTIVE",parse(v),v.effectiveAt());
    }
    // 校验历史版本状态并生成历史条目。
    private Entry entry(Version v) {
        // 若值或权限集合不符合当前业务允许范围，立即返回或拒绝继续处理。
        if(v.version()<1 || !Set.of("ACTIVE","RETIRED").contains(v.status()) || v.effectiveAt()==null) throw unavailable();
        // 构造并返回Entry对象，字段按下方实参组织。
        return new Entry(v.version(),v.status(),parse(v),v.effectiveAt());
    }
    // 严格解析持久化配置 JSON，并校验字段类型及取值范围。
    private KnowledgeRetrievalSettings parse(Version v) {
        // 若配置被标为敏感或其版本、状态、生效时间不合法，立即返回或拒绝继续处理。
        if(v.sensitive())throw unavailable();
        // 取得v经 valueJson 处理得到的业务值，保存为解析中的数值或 JSON 节点供后续使用。
        JsonNode n=read(v.valueJson());
        // 若数据长度、数量或结构不符合当前约束，立即返回或拒绝继续处理。
        if(n.size()!=3)throw unavailable();
        // 返回将已校验的 JSON 节点构造成知识检索参数的结果。
        return typed(n.get("similarityThreshold"),n.get("bm25TopK"),n.get("knnTopK"));
    }
    // 严格读取限长 JSON 对象，拒绝重复字段、尾随值和非对象内容。
    private JsonNode read(String json) {
        // 若配置 JSON 文本为空，立即返回或拒绝继续处理。
        if(json==null || json.length()>1024)throw unavailable();
        // 尝试读取并解析有效配置，失败时按后续异常分支转换业务错误。
        try { JsonNode n=JSON.readTree(json);if(n==null || !n.isObject())throw unavailable();return n; }
        // 处理文件读写或 JSON 编解码失败，按本分支约定报错或保留清理进度。
        catch(java.io.IOException | IllegalArgumentException ex){throw unavailable();}
    }
    // 将已校验的 JSON 节点构造成知识检索参数。
    private KnowledgeRetrievalSettings typed(JsonNode threshold,JsonNode bm25,JsonNode knn) {
        // 若相似度阈值节点为空，立即返回或拒绝继续处理。
        if(threshold==null || !threshold.isNumber() || !integer(bm25) || !integer(knn))throw unavailable();
        // 尝试读取并解析有效配置，失败时按后续异常分支转换业务错误。
        try{return new KnowledgeRetrievalSettings(threshold.decimalValue(),bm25.intValue(),knn.intValue());}
        // 捕获本次处理失败，执行下方错误转换、失败标记或资源清理。
        catch(IllegalArgumentException ex){throw unavailable();}
    }
    // 校验 JSON 值必须是可转换为 int 的整数。
    private boolean integer(JsonNode n){return n!=null && n.isIntegralNumber() && n.canConvertToInt();}
    // 将类型化配置序列化为只包含约定字段的 JSON。
    private String json(KnowledgeRetrievalSettings limits) {
        // 仅以类型化配置中的约定字段构造 JSON，数值或布尔值保持其真实类型。
        return "{\"similarityThreshold\":"+limits.similarityThreshold().toPlainString()+",\"bm25TopK\":"+limits.bm25TopK()+",\"knnTopK\":"+limits.knnTopK()+"}";
    }
    // 构造输入参数校验失败错误。
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Expected version and knowledge retrieval policy are invalid.");}
    // 构造状态或版本冲突错误，要求调用方刷新后重试。
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Knowledge retrieval settings changed; refresh and retry.");}
    // 构造依赖暂不可用的 API 异常。
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Knowledge retrieval settings are temporarily unavailable.");}
    // 以不可变记录承载知识检索阈值与召回数量配置的 Effective，供层间传递或形成快照。
    public record Effective(int version,String source,KnowledgeRetrievalSettings limits,Instant effectiveAt) { }
    // 以不可变记录承载知识检索阈值与召回数量配置的 Entry，供层间传递或形成快照。
    public record Entry(int version,String status,KnowledgeRetrievalSettings limits,Instant effectiveAt) { }
    // 以不可变记录承载知识检索阈值与召回数量配置的 Snapshot，供层间传递或形成快照。
    public record Snapshot(Effective effective,KnowledgeRetrievalSettings deploymentDefaults,List<Entry> history) {
        // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
        public Snapshot { history=List.copyOf(history); }
    }
}
