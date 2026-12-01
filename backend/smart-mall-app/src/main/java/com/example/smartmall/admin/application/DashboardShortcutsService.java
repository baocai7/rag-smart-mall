// 声明工作台快捷入口所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.application;

// 引入 DashboardShortcutRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.DashboardShortcutRepository;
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
// 引入 LinkedHashSet：使用集合、可选值、编码及文本工具。
import java.util.LinkedHashSet;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 Collectors：使用集合、可选值、编码及文本工具。
import java.util.stream.Collectors;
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

/** B01 work-area shortcuts, not a replacement permission tree or authority to execute destination actions. */
// 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
@Service
// 工作台快捷入口：按显式工作角色及其完整权限集过滤固定本地路由，再向数据库复核；入口展示本身不赋予目标操作权限。
public class DashboardShortcutsService {
    // 约定 DEFINITIONS：工作台快捷入口使用的固定参数，集中约束 DEFINITIONS 的取值。
    private static final List<Definition> DEFINITIONS=List.of(
            // 传入按快捷入口键查找路由及权限定义的结果，对应上方调用或结果构造中的参数。
            definition("CATALOG_PRODUCTS","商品管理","/catalog/products","PRODUCT_OPERATOR","catalog:manage"),
            // 传入按快捷入口键查找路由及权限定义的结果，对应上方调用或结果构造中的参数。
            definition("PRODUCT_INDEX_JOBS","商品索引任务","/index-sync","PRODUCT_OPERATOR","catalog:manage","index-job:manage"),
            // 传入按快捷入口键查找路由及权限定义的结果，对应上方调用或结果构造中的参数。
            definition("KNOWLEDGE_SOURCES","知识来源","/knowledge/sources","PRODUCT_OPERATOR","knowledge:manage"),
            // 传入按快捷入口键查找路由及权限定义的结果，对应上方调用或结果构造中的参数。
            definition("KNOWLEDGE_JOBS","知识任务","/knowledge/jobs","PRODUCT_OPERATOR","knowledge:manage"),
            // 传入按快捷入口键查找路由及权限定义的结果，对应上方调用或结果构造中的参数。
            definition("SUPPORT_CONVERSATIONS","咨询队列","/cs/inbox","CUSTOMER_SERVICE","cs-conversation:read"),
            // 传入按快捷入口键查找路由及权限定义的结果，对应上方调用或结果构造中的参数。
            definition("FAQ_REVIEW","FAQ 管理","/cs/faq","CUSTOMER_SERVICE","faq:manage"),
            // 传入按快捷入口键查找路由及权限定义的结果，对应上方调用或结果构造中的参数。
            definition("FULFILLMENT_QUEUE","待履约队列","/fulfillment/queue","FULFILLMENT_OPERATOR","fulfillment:manage"),
            // 传入按快捷入口键查找路由及权限定义的结果，对应上方调用或结果构造中的参数。
            definition("INVENTORY_ADJUSTMENTS","库存盘点调整","/fulfillment/inventory","FULFILLMENT_OPERATOR","inventory:manage"),
            // 传入按快捷入口键查找路由及权限定义的结果，对应上方调用或结果构造中的参数。
            definition("PLATFORM_HEALTH","健康与任务","/governance/health","PLATFORM_ADMIN","health:read"),
            // 传入按快捷入口键查找路由及权限定义的结果，对应上方调用或结果构造中的参数。
            definition("AUDIT_LOGS","审计日志","/governance/audit","PLATFORM_ADMIN","audit:read"),
            // 传入按快捷入口键查找路由及权限定义的结果，对应上方调用或结果构造中的参数。
            definition("RBAC_ASSIGNMENTS","用户角色","/system/user-roles","PLATFORM_ADMIN","rbac:manage"));
    // 声明可注入时钟依赖，由构造器注入后供业务使用。
    private final Clock clock;
    // 声明工作台快捷入口数据仓储依赖，由构造器注入后供业务使用。
    private final DashboardShortcutRepository repository;
    // 声明当前请求身份提供器依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider principals;
    // 通过构造器接收工作台快捷入口所需依赖，并保存供后续业务调用。
    public DashboardShortcutsService(Clock clock, DashboardShortcutRepository repository, CurrentPrincipalProvider principals) {
        // 保存可注入时钟、工作台快捷入口数据仓储、当前请求身份提供器依赖或配置，供实例方法复用。
        this.clock=clock;this.repository=repository;this.principals=principals;
    }
    // 声明只读事务，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 读取工作台快捷入口并组织返回快照。
    public Snapshot read(CurrentPrincipal actor) {
        // 若操作者认证主体为空，立即返回或拒绝继续处理。
        if(actor==null || actor.userId()<=0) throw new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.");
        // 取得按映射、过滤或排序规则处理后的集合，保存为当前页数据供后续使用。
        var items=DEFINITIONS.stream().filter(d->actor.roles().contains(d.role()) && actor.permissions().containsAll(d.permissions()))
                // 把当前元素转换为响应、业务值或视图。
                .map(d->new Shortcut(d.code(),d.title(),d.route())).toList();
        // 若当前页数据中没有记录，立即返回或拒绝继续处理。
        if(items.isEmpty()) throw new ApiException(ErrorCode.ACCESS_DENIED,"No authorized work-area shortcut is available.");
        // 取得按映射、过滤或排序规则处理后的集合，保存为快捷入口编码集合供后续使用。
        Set<String> codes=items.stream().map(Shortcut::code).collect(Collectors.toCollection(LinkedHashSet::new));
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为最初通过授权的用户 ID供后续使用。
            long authorized=authorize(actor,codes);
            // 取得Snapshot对象，保存为工作台快捷入口的读取快照供后续使用。
            Snapshot result=new Snapshot(clock.instant(),items);
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(authorized,codes);
            // 返回工作台快捷入口的读取快照。
            return result;
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException e) {
            // 以依赖不可用错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Dashboard shortcuts are currently unavailable.");
        }
    }
    // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
    private long authorize(CurrentPrincipal actor, Set<String> codes) {
        // 取得当前请求的有效认证主体，保存为当前记录或身份供后续使用。
        long current=principals.current().filter(p->p.userId()>0)
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        // 若身份与最初授权的操作者不一致，进入此分支处理。
        if(current!=actor.userId() || !repository.mayRead(current,codes)) {
            // 以权限不足错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.ACCESS_DENIED,"Current dashboard shortcut permission is required.");
        }
        // 返回当前记录或身份。
        return current;
    }
    // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
    private void recheck(long actor, Set<String> codes) {
        // 取得当前请求的有效认证主体，保存为当前记录或身份供后续使用。
        long current=principals.current().filter(p->p.userId()>0)
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        // 若身份与最初授权的操作者不一致，进入此分支处理。
        if(current!=actor || !repository.mayRead(current,codes)) {
            // 以权限不足错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.ACCESS_DENIED,"Current dashboard shortcut permission is required.");
        }
    }
    // 按快捷入口键查找路由及权限定义。
    private static Definition definition(String code,String title,String route,String role,String... permissions) {
        // 构造并返回Definition对象，字段按下方实参组织。
        return new Definition(code,title,route,role,Set.of(permissions));
    }
    // 以不可变记录承载工作台快捷入口的 Definition，供层间传递或形成快照。
    private record Definition(String code,String title,String route,String role,Set<String> permissions) { }
    // 以不可变记录承载工作台快捷入口的 Snapshot，供层间传递或形成快照。
    public record Snapshot(Instant generatedAt,List<Shortcut> items) { }
    // 以不可变记录承载工作台快捷入口的 Shortcut，供层间传递或形成快照。
    public record Shortcut(String code,String title,String route) { }
}
