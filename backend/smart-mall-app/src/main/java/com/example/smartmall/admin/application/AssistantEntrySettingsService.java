// 声明AI 助手入口开关配置所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.application;

// 引入 AssistantEntrySettingsRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AssistantEntrySettingsRepository;
// 引入 Version：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AssistantEntrySettingsRepository.Version;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.*;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.*;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.trace.*;
// 引入 JsonParser：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.core.JsonParser;
// 引入 *：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.*;
// 引入 Instant：处理业务时间、时区及有效期。
import java.time.Instant;
// 引入 *：使用集合、可选值、编码及文本工具。
import java.util.*;
// 引入 *：识别数据库访问失败与约束冲突。
import org.springframework.dao.*;
// 引入 Service：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Service;
// 引入 *：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.*;

// 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
@Service
// AI 助手入口开关配置：编排业务校验、授权检查与依赖调用。
public class AssistantEntrySettingsService implements AssistantEntryGate {
    // Preserve existing public/user entry behavior; this is not inferred from frontend Mock values.
    // 约定 DEFAULTS：AI 助手入口开关配置使用的固定参数，集中约束 DEFAULTS 的取值。
    private static final AssistantEntryFlags DEFAULTS=new AssistantEntryFlags(true,true,true);
    // 约定 JSON：复用严格 JSON 读取器，拒绝重复字段、额外尾随数据或不合类型的值。
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class)
            // 启用此 JSON 读取选项，严格约束数值精度、重复键或尾随内容。
            .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    // 声明AI 助手入口开关配置数据仓储依赖，由构造器注入后供业务使用。
    private final AssistantEntrySettingsRepository repository;
    // 声明当前请求身份提供器依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider principals;
    // 声明traces依赖，由构造器注入后供业务使用。
    private final TraceIdGenerator traces;
    // 通过构造器接收AI 助手入口开关配置所需依赖，并保存供后续业务调用。
    public AssistantEntrySettingsService(AssistantEntrySettingsRepository repository,CurrentPrincipalProvider principals,TraceIdGenerator traces){this.repository=repository;this.principals=principals;this.traces=traces;}
    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 声明只读事务，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 按当前配置检查入口是否允许调用。
    public void check(boolean guide) {
        // 取得当前请求的有效认证主体，保存为flags供后续使用。
        var flags=load();boolean guest=principals.current().filter(p->p.userId()>0).isEmpty();
        // 若flags经 aiGuide 处理得到的业务值，进入此分支处理。
        if((guide&&!flags.aiGuide()) || (!guide&&!flags.aiChat()) || (guest&&!flags.guestAiChat()))
            // 以依赖不可用错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"This assistant entry is temporarily disabled.");
    }
    // 声明只读事务，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 读取 AI 助手入口开关并计算可用能力。
    public AssistantEntryFlags capabilities(){return load();}
    // 加载并解析 AI 助手入口配置。
    private AssistantEntryFlags load(){try{return effective(repository.active()).flags();}catch(DataAccessException e){throw unavailable();}}
    // 声明只读事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(readOnly=true,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 读取AI 助手入口开关配置并组织返回快照。
    public Snapshot read(){
        // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为通过授权的操作者 ID供后续使用。
        long actor=authorize();
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try{
            // 取得读取当前生效的配置版本的结果，保存为首次读到的配置或记录供后续使用。
            var observed=repository.active();
            // 取得Snapshot对象，保存为本次读取结果快照供后续使用。
            var snapshot=new Snapshot(effective(observed),DEFAULTS,repository.history().stream().map(this::entry).toList());
            // 取得读取当前生效的配置版本的结果，保存为复读得到的最新记录供后续使用。
            var latest=repository.active();
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 若前后两次配置观察结果不同，存在并发变更，立即返回或拒绝继续处理。
            if(!observed.equals(latest))throw conflict();
            // 返回本次读取结果快照。
            return snapshot;
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        }catch(DataAccessException e){throw unavailable();}
    }
    // 声明事务边界，使用读已提交隔离，限制事务执行时长。
    @Transactional(isolation=Isolation.READ_COMMITTED,timeout=5)
    // 检查预期版本，发布AI 助手入口开关配置并记录变更审计。
    public Effective publish(int expectedVersion,AssistantEntryFlags flags) {
        // 若预期版本或输入配置不满足发布约束，立即返回或拒绝继续处理。
        if(expectedVersion<0 || expectedVersion==Integer.MAX_VALUE || flags==null)throw invalid();
        // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为通过授权的操作者 ID供后续使用。
        long actor=authorize();
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得读取当前生效的配置版本的结果，保存为发布前的有效配置供后续使用。
            var previous=effective(repository.active());
            // 若实际版本不匹配调用方预期，或条件更新已被其他请求抢先完成，立即返回或拒绝继续处理。
            if(previous.version()!=expectedVersion || (expectedVersion>0&&!repository.retire(expectedVersion)))throw conflict();
            // 取得计算后续配置版本号的结果，保存为next供后续使用。
            int next=repository.nextVersion();if(next<1)throw unavailable();
            // 取得持久化新的配置版本并返回记录的结果，保存为新插入的版本记录供后续使用。
            var inserted=repository.insert(next,json(flags),actor);var result=effective(Optional.of(inserted));
            // 持久化本次操作的审计信息。
            repository.audit(actor,TraceContext.currentTraceId().orElseGet(traces::next),inserted.id(),json(previous.flags()),json(result.flags()));
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 返回本次处理结果。
            return result;
        // 将唯一约束竞争转换为状态冲突，避免并发发布被误报为内部错误。
        }catch(DuplicateKeyException e){throw conflict();}catch(DataAccessException e){throw unavailable();}
    }
    // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
    private long authorize(){long actor=principals.current().filter(p->p.userId()>0).orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();try{if(!repository.mayManage(actor))throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform configuration permission is required.");return actor;}catch(DataAccessException e){throw unavailable();}}
    // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
    private void recheck(long actor){if(authorize()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform configuration permission is required.");}
    // 校验生效版本并转成类型化配置；无配置时才使用允许的默认来源。
    private Effective effective(Optional<Version> row){if(row.isEmpty())return new Effective(0,"COMPATIBILITY_DEFAULT",DEFAULTS,null);var v=row.get();if(v.version()<1||!"ACTIVE".equals(v.status())||v.effectiveAt()==null)throw unavailable();return new Effective(v.version(),"DATABASE_ACTIVE",parse(v),v.effectiveAt());}
    // 校验历史版本状态并生成历史条目。
    private Entry entry(Version v){if(v.version()<1||!Set.of("ACTIVE","RETIRED").contains(v.status())||v.effectiveAt()==null)throw unavailable();return new Entry(v.version(),v.status(),parse(v),v.effectiveAt());}
    // 严格解析持久化配置 JSON，并校验字段类型及取值范围。
    private AssistantEntryFlags parse(Version v){if(v.sensitive()||v.valueJson()==null||v.valueJson().length()>256)throw unavailable();try{JsonNode n=JSON.readTree(v.valueJson());if(n==null||!n.isObject()||n.size()!=3||!bool(n.get("aiChat"))||!bool(n.get("aiGuide"))||!bool(n.get("guestAiChat")))throw unavailable();return new AssistantEntryFlags(n.get("aiChat").booleanValue(),n.get("aiGuide").booleanValue(),n.get("guestAiChat").booleanValue());}catch(java.io.IOException e){throw unavailable();}}
    // 校验 JSON 值必须是真正的布尔值。
    private boolean bool(JsonNode n){return n!=null&&n.isBoolean();}
    // 将类型化配置序列化为只包含约定字段的 JSON。
    private String json(AssistantEntryFlags f){return "{\"aiChat\":"+f.aiChat()+",\"aiGuide\":"+f.aiGuide()+",\"guestAiChat\":"+f.guestAiChat()+"}";}
    // 构造输入参数校验失败错误。
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Expected version and assistant entry flags are invalid.");}
    // 构造状态或版本冲突错误，要求调用方刷新后重试。
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Assistant entry settings changed; refresh and retry.");}
    // 构造依赖暂不可用的 API 异常。
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Assistant entry settings are temporarily unavailable.");}
    // 以不可变记录承载AI 助手入口开关配置的 Effective，供层间传递或形成快照。
    public record Effective(int version,String source,AssistantEntryFlags flags,Instant effectiveAt) { }
    // 以不可变记录承载AI 助手入口开关配置的 Entry，供层间传递或形成快照。
    public record Entry(int version,String status,AssistantEntryFlags flags,Instant effectiveAt) { }
    // 以不可变记录承载AI 助手入口开关配置的 Snapshot，供层间传递或形成快照。
    public record Snapshot(Effective effective,AssistantEntryFlags compatibilityDefaults,List<Entry> history){public Snapshot{history=List.copyOf(history);}}
}
