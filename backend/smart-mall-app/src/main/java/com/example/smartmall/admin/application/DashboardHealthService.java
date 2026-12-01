// 声明工作台健康摘要所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.application;

// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 Clock：处理业务时间、时区及有效期。
import java.time.Clock;
// 引入 Instant：处理业务时间、时区及有效期。
import java.time.Instant;
// 引入 LinkedHashMap：使用集合、可选值、编码及文本工具。
import java.util.LinkedHashMap;
// 引入 Map：使用集合、可选值、编码及文本工具。
import java.util.Map;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 DataAccessException：识别数据库访问失败与约束冲突。
import org.springframework.dao.DataAccessException;
// 引入 Service：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Service;
// 引入 TransactionException：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.TransactionException;
// 引入 Isolation：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Isolation;
// 引入 Propagation：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Transactional;

/** Fixed, sanitized B01 health projection. Model configuration is never a provider-health assertion. */
// 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
@Service
// 工作台健康摘要：仅输出固定组件和状态码；模型只报告配置状态与未探测标记，不据此宣称模型提供方运行正常。
public class DashboardHealthService {
    // 约定 HEALTH_CODES：工作台健康摘要使用的固定参数，集中约束 HEALTH_CODES 的取值。
    private static final Set<String> HEALTH_CODES=Set.of("UP","DOWN","OUT_OF_SERVICE","UNKNOWN");
    // 约定 COMPONENTS：允许查询的告警组件。
    private static final Map<String,String> COMPONENTS=Map.of(
            // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
            "database","db","redis","redis","search","elasticsearch","objectStorage","minio");
    // 声明平台健康快照端口依赖，由构造器注入后供业务使用。
    private final AdminHealthSnapshotPort health;
    // 声明可注入时钟依赖，由构造器注入后供业务使用。
    private final Clock clock;
    // 声明当前请求身份提供器依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider principals;
    // 通过构造器接收工作台健康摘要所需依赖，并保存供后续业务调用。
    public DashboardHealthService(AdminHealthSnapshotPort health,Clock clock,
            // 接收当前请求身份提供器，供本方法或记录组件使用。
            CurrentPrincipalProvider principals) {
        // 保存平台健康快照端口、可注入时钟、当前请求身份提供器依赖或配置，供实例方法复用。
        this.health=health;this.clock=clock;this.principals=principals;
    }

    // 声明只读事务，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 读取工作台健康摘要并组织返回快照。
    public Snapshot read(CurrentPrincipal actor) {
        // 若操作者认证主体为空，立即返回或拒绝继续处理。
        if(actor==null || actor.userId()<=0) throw new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.");
        // 若值或权限集合不符合当前业务允许范围，进入此分支处理。
        if(!actor.roles().contains("PLATFORM_ADMIN") || !actor.hasPermission("health:read")) {
            // 以权限不足错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.ACCESS_DENIED,"Platform health access is required.");
        }
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为最初通过授权的用户 ID供后续使用。
            long authorized = authorize(actor);
            // 声明平台健康或任务快照，用于当前请求、记录组件或方法参数传递。
            AdminHealthSnapshotPort.AdminHealthSnapshot source;
            // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
            try { source=health.snapshot(); }
            // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
            catch (DataAccessException | TransactionException e) { throw e; }
            // 处理运行时失败；按本分支释放资源、记录清理故障或保持原异常。
            catch (RuntimeException ex) { return unavailable(); }
            // 若平台健康或任务快照为空，立即返回或拒绝继续处理。
            if(source==null) return unavailable();
            // 取得保留插入顺序的映射，保存为组件状态集合供后续使用。
            var components=new LinkedHashMap<String,String>();
            // 只投影约定的数据库、Redis、搜索和对象存储组件，缺失或未知状态统一标为 UNKNOWN。
            COMPONENTS.forEach((name,key)->components.put(name,code(source.components()==null?null:source.components().get(key))));
            // 取得校验健康状态只使用允许的公开编码的结果，保存为应用自身健康状态供后续使用。
            String application=code(source.status());
            // 取得按组件状态汇总工作台健康结论的结果，保存为汇总健康状态供后续使用。
            String overall=aggregate(application,components);
            // 取得保留插入顺序的映射，保存为模型配置状态映射供后续使用。
            var models=new LinkedHashMap<String,ModelConfiguration>();
            // 逐项处理List经 of 处理得到的业务值，使每条记录遵循相同业务规则。
            for(String name:java.util.List.of("chat","embedding")) {
                // 取得根据平台健康或任务快照经 models 处理得到的业务值选择空值或平台健康或任务快照经 models 处理得到的业务值，保存为单个模型配置状态供后续使用。
                var model=source.models()==null?null:source.models().get(name);
                // 取得根据单个模型配置状态为空选择约定的文本或状态常量或校验模型配置状态只使用约定的公开状态码的结果，保存为状态编码供后续使用。
                String status=model==null?"UNKNOWN":configurationCode(model.status());
                // 向模型配置状态映射建立键与业务值的对应关系。
                models.put(name,new ModelConfiguration(status,"NOT_PROBED"));
            }
            // 取得按映射、过滤或排序规则处理后的集合，保存为结果是否存在不可用项供后续使用。
            boolean degraded=!overall.equals("UP") || models.values().stream().anyMatch(m->!m.configuration().equals("CONFIGURED"));
            // 取得Snapshot对象，保存为工作台健康摘要的读取快照供后续使用。
            Snapshot result=new Snapshot(clock.instant(),overall,application,degraded,Map.copyOf(components),Map.copyOf(models),null);
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(authorized);
            // 返回工作台健康摘要的读取快照。
            return result;
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException e) {
            // 以依赖不可用错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Dashboard health is currently unavailable.");
        }
    }
    // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
    private long authorize(CurrentPrincipal actor) {
        // 取得当前请求的有效认证主体，保存为当前记录或身份供后续使用。
        long current = principals.current().filter(p -> p.userId() > 0)
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        // 若数据库实时授权检查未通过，进入此分支处理。
        if (current != actor.userId() || !health.mayRead(current)) {
            // 以权限不足错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform health permission is required.");
        }
        // 返回当前记录或身份。
        return current;
    }
    // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
    private void recheck(long actor) {
        // 取得当前请求的有效认证主体，保存为当前记录或身份供后续使用。
        long current = principals.current().filter(p -> p.userId() > 0)
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        // 若数据库实时授权检查未通过，进入此分支处理。
        if (current != actor || !health.mayRead(current)) {
            // 以权限不足错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform health permission is required.");
        }
    }
    // 构造显式不可用的健康快照，模型标为未知且未探测，附上依赖不可用错误码。
    private Snapshot unavailable() {
        // 取得保留插入顺序的映射，保存为组件状态集合供后续使用。
        var components=new LinkedHashMap<String,String>();COMPONENTS.keySet().forEach(key->components.put(key,"UNAVAILABLE"));
        // 取得ModelConfiguration对象，保存为未知且未探测的模型状态供后续使用。
        var unknown=new ModelConfiguration("UNKNOWN","NOT_PROBED");
        // 构造并返回Snapshot对象，字段按下方实参组织。
        return new Snapshot(clock.instant(),"UNAVAILABLE","UNAVAILABLE",true,Map.copyOf(components),
                // 传入Map经 of 处理得到的业务值、业务错误码 DEPENDENCY_UNAVAILABLE.code()，按上方方法或记录构造器的参数顺序绑定。
                Map.of("chat",unknown,"embedding",unknown),ErrorCode.DEPENDENCY_UNAVAILABLE.code());
    }
    // 校验健康状态只使用允许的公开编码。
    private static String code(String value) { return HEALTH_CODES.contains(value==null?"":value)?value:"UNKNOWN"; }
    // 校验模型配置状态只使用约定的公开状态码。
    private static String configurationCode(String value) {
        // 返回当前格式、状态、成员或数量检查的布尔判定。
        return "CONFIGURED".equals(value)?"CONFIGURED":"NOT_CONFIGURED".equals(value)?"NOT_CONFIGURED":"UNKNOWN";
    }
    // 按组件状态汇总工作台健康结论。
    private static String aggregate(String application,Map<String,String> components) {
        // 若值或权限集合满足当前业务允许范围，立即返回或拒绝继续处理。
        if(application.equals("DOWN") || components.containsValue("DOWN")) return "DOWN";
        // 若值或权限集合满足当前业务允许范围，立即返回或拒绝继续处理。
        if(application.equals("OUT_OF_SERVICE") || components.containsValue("OUT_OF_SERVICE")) return "OUT_OF_SERVICE";
        // 若值或权限集合不符合当前业务允许范围，立即返回或拒绝继续处理。
        if(!application.equals("UP") || components.containsValue("UNKNOWN")) return "UNKNOWN";
        // 返回约定的文本或状态常量。
        return "UP";
    }
    // 以不可变记录承载工作台健康摘要的 Snapshot，供层间传递或形成快照。
    public record Snapshot(Instant checkedAt,String status,String applicationStatus,boolean degraded,
            // 接收模型配置状态映射、允许对外公开的错误码，供本方法或记录组件使用。
            Map<String,String> infrastructure,Map<String,ModelConfiguration> models,String errorCode) { }
    // 以不可变记录承载工作台健康摘要的 ModelConfiguration，供层间传递或形成快照。
    public record ModelConfiguration(String configuration,String probeStatus) { }
}
