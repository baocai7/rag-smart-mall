// 声明工作台待办任务所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.application;

// 引入 *：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.*;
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
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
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

// 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
@Service
// 工作台待办：同时检查工作角色、指标权限及数据库授权，按任务类型校验安全投影，并为履约任务限定用户仓库范围。
public class DashboardTasksService {
    // 声明工作台待办任务数据仓储依赖，由构造器注入后供业务使用。
    private final DashboardTaskRepository repository;
    // 声明可注入时钟依赖，由构造器注入后供业务使用。
    private final Clock clock;
    // 声明当前请求身份提供器依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider principals;
    // 通过构造器接收工作台待办任务所需依赖，并保存供后续业务调用。
    public DashboardTasksService(DashboardTaskRepository repository,Clock clock,CurrentPrincipalProvider principals) {
        // 保存工作台待办任务数据仓储、可注入时钟、当前请求身份提供器依赖或配置，供实例方法复用。
        this.repository=repository;this.clock=clock;this.principals=principals;
    }
    // 声明只读事务，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 读取工作台待办任务并组织返回快照。
    public Snapshot read(CurrentPrincipal actor,DashboardTaskQuery query) {
        // 若操作者认证主体为空，立即返回或拒绝继续处理。
        if(actor==null || actor.userId()<=0) throw new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.");
        // 若已校验的查询条件为空，立即返回或拒绝继续处理。
        if(query==null) throw new ApiException(ErrorCode.VALIDATION_FAILED,"A dashboard task query is required.");
        // 取得按工作台待办指标确定所需权限集合的结果，保存为当前操作必需的权限集合供后续使用。
        Set<String> required=required(query.metric());
        // 取得选择业务操作记录或待办指标对应的角色的结果，保存为角色编码供后续使用。
        String role=role(query.metric());
        // 若值或权限集合不符合当前业务允许范围，进入此分支处理。
        if(!actor.roles().contains(role) || !actor.permissions().containsAll(required)) {
            // 以权限不足错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.ACCESS_DENIED,"The requested work-area task list is not authorized.");
        }
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为最初通过授权的用户 ID供后续使用。
            long authorized=authorize(actor,query.metric());
            // 声明页码，用于当前请求、记录组件或方法参数传递。
            DashboardTaskRepository.Page page;
            // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
            try {
                // 更新页码为已校验的查询条件经 metric 处理得到的业务值。
                page=query.metric()==DashboardMetric.FULFILLMENT_WAITING
                        // 查询fulfillmentPage。
                        ?repository.findFulfillmentPage(query,actor.userId(),actor.roles().contains("PLATFORM_ADMIN"))
                        // 按筛选条件查询总数和当前页数据。
                        :repository.findPage(query);
            // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
            } catch(DataAccessException | TransactionException ex) { throw unavailable(); }
            // 若页码为空，进入此分支处理。
            if(page==null || page.items().size()>query.size() || !page.items().isEmpty() && query.offset()+page.items().size()>page.total()
                    // 继续以或组合条件：按映射、过滤或排序规则处理后的集合。
                    || page.items().stream().anyMatch(row->!valid(row,query.metric()))) throw unavailable();
            // 取得按当前业务参数计算或拼接得到的值，保存为工作台卡片跳转路径供后续使用。
            String route=switch(query.metric()) { case CATALOG_REVIEW -> "/catalog/products";case PRODUCT_INDEX_FAILURES -> "/index-sync";case PLATFORM_ALERTS -> "/governance/health";case SUPPORT_ACTIVE -> "/cs/inbox";case FULFILLMENT_WAITING -> "/fulfillment/queue";default -> "/knowledge/jobs"; };
            // 取得Item对象，保存为当前页数据供后续使用。
            var items=page.items().stream().map(row->new Item(row.id(),row.resourceId(),row.taskType(),row.status(),row.updatedAt(),row.errorCode(),
                    // 传入根据已校验的查询条件经 metric 处理得到的业务值选择按当前业务参数计算或拼接得到的值或工作台卡片跳转路径、单条查询结果经 warehouseId 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                    query.metric()==DashboardMetric.CATALOG_REVIEW?route+"/"+row.resourceId():route,row.warehouseId())).toList();
            // 取得Snapshot对象，保存为工作台待办任务的读取快照供后续使用。
            Snapshot result=new Snapshot(clock.instant(),query.metric().name(),page.total(),query.page(),query.size(),items);
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(authorized,query.metric());
            // 返回工作台待办任务的读取快照。
            return result;
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch(DataAccessException | TransactionException e) {
            // 构造依赖暂不可用的 API 异常。
            throw unavailable();
        }
    }
    // 按工作台待办指标确定所需权限集合。
    private Set<String> required(DashboardMetric metric) {
        // 按枚举或状态选择相应的业务值，分支涵盖下方支持的类型。
        return switch(metric) {
            // 为 case CATALOG_REVIEW 返回此分支定义的权限、路由、状态或有效性判定。
            case CATALOG_REVIEW -> Set.of("catalog:manage");
            // 为 case PRODUCT_INDEX_FAILURES 返回此分支定义的权限、路由、状态或有效性判定。
            case PRODUCT_INDEX_FAILURES -> Set.of("catalog:manage","index-job:manage");
            // 为 case KNOWLEDGE_INDEX_FAILURES 返回此分支定义的权限、路由、状态或有效性判定。
            case KNOWLEDGE_INDEX_FAILURES -> Set.of("knowledge:manage","index-job:manage");
            // 为 case FULFILLMENT_WAITING 返回此分支定义的权限、路由、状态或有效性判定。
            case FULFILLMENT_WAITING -> Set.of("fulfillment:manage");
            // 为 case SUPPORT_ACTIVE 返回此分支定义的权限、路由、状态或有效性判定。
            case SUPPORT_ACTIVE -> Set.of("cs-conversation:read");
            // 为 case PLATFORM_ALERTS 返回此分支定义的权限、路由、状态或有效性判定。
            case PLATFORM_ALERTS -> Set.of("health:read","alert:manage");
            // 为 default 返回此分支定义的权限、路由、状态或有效性判定。
            default -> throw new ApiException(ErrorCode.VALIDATION_FAILED,"Unsupported dashboard task metric.");
        };
    }
    // 按指标映射必须具备的工作角色，平台、客服、履约和商品岗位分别限定。
    private String role(DashboardMetric metric) {
        // 返回根据当前表达式确定的业务值选择约定的文本或状态常量或根据当前表达式确定的业务值选择约定的文本或状态常量或根据当前表达式确定的业务值选择约定的文本或状态常量或约定的文本或状态常量。
        return metric==DashboardMetric.PLATFORM_ALERTS?"PLATFORM_ADMIN":metric==DashboardMetric.SUPPORT_ACTIVE?"CUSTOMER_SERVICE":metric==DashboardMetric.FULFILLMENT_WAITING?"FULFILLMENT_OPERATOR":"PRODUCT_OPERATOR";
    }
    // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
    private long authorize(CurrentPrincipal actor,DashboardMetric metric) {
        // 取得当前请求的有效认证主体，保存为当前记录或身份供后续使用。
        long current=principals.current().filter(p->p.userId()>0)
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        // 若身份与最初授权的操作者不一致，进入此分支处理。
        if(current!=actor.userId() || !repository.mayRead(current,metric)) {
            // 以权限不足错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.ACCESS_DENIED,"Current dashboard task permission is required.");
        }
        // 返回当前记录或身份。
        return current;
    }
    // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
    private void recheck(long actor,DashboardMetric metric) {
        // 取得当前请求的有效认证主体，保存为当前记录或身份供后续使用。
        long current=principals.current().filter(p->p.userId()>0)
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        // 若身份与最初授权的操作者不一致，进入此分支处理。
        if(current!=actor || !repository.mayRead(current,metric)) {
            // 以权限不足错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.ACCESS_DENIED,"Current dashboard task permission is required.");
        }
    }
    // 校验待办记录的 ID、任务类型、状态及安全错误码等约束。
    private boolean valid(DashboardTaskRepository.Row row,DashboardMetric metric) {
        // 若当前表达式确定的业务值，立即返回或拒绝继续处理。
        if(metric==DashboardMetric.FULFILLMENT_WAITING) return row!=null && numeric(row.resourceId()) && numeric(row.warehouseId())
                // 继续以且组合条件：按当前业务参数计算或拼接得到的值。
                && (row.resourceId()+":"+row.warehouseId()).equals(row.id()) && row.updatedAt()!=null && row.errorCode()==null
                // 继续以且组合条件：值或权限集合满足当前业务允许范围。
                && "FULFILLMENT_GROUP".equals(row.taskType()) && Set.of("PAID","PICKING").contains(row.status()==null?"":row.status());
        // 若单条查询结果为空，进入此分支处理。
        if(row==null || row.warehouseId()!=null || row.id()==null || !row.id().matches("[1-9][0-9]{0,19}") || row.resourceId()==null
                // 继续以或组合条件：值或权限集合不符合当前业务允许范围。
                || !row.resourceId().matches("[1-9][0-9]{0,19}") || row.updatedAt()==null
                // 继续以或组合条件：值或权限集合不符合当前业务允许范围。
                || (metric==DashboardMetric.PRODUCT_INDEX_FAILURES || metric==DashboardMetric.KNOWLEDGE_INDEX_FAILURES) && !DashboardTaskRepository.SAFE_ERROR_CODES.contains(row.errorCode()==null?"":row.errorCode())) return false;
        // 按枚举或状态选择相应的业务值，分支涵盖下方支持的类型。
        return switch(metric) {
            // 为 case CATALOG_REVIEW 返回此分支定义的权限、路由、状态或有效性判定。
            case CATALOG_REVIEW -> "PRODUCT_REVIEW".equals(row.taskType()) && "PENDING_REVIEW".equals(row.status()) && row.errorCode()==null;
            // 为 case PRODUCT_INDEX_FAILURES 返回此分支定义的权限、路由、状态或有效性判定。
            case PRODUCT_INDEX_FAILURES -> Set.of("PRODUCT_UPSERT","PRODUCT_DELETE").contains(row.taskType()==null?"":row.taskType()) && "FAILED".equals(row.status());
            // 为 case KNOWLEDGE_INDEX_FAILURES 返回此分支定义的权限、路由、状态或有效性判定。
            case KNOWLEDGE_INDEX_FAILURES -> Set.of("KNOWLEDGE_INDEX","KNOWLEDGE_DELETE").contains(row.taskType()==null?"":row.taskType()) && "FAILED".equals(row.status());
            // 为 case PLATFORM_ALERTS 返回此分支定义的权限、路由、状态或有效性判定。
            case PLATFORM_ALERTS -> row.id().equals(row.resourceId()) && "PLATFORM_ALERT".equals(row.taskType()) && Set.of("OPEN","ACKNOWLEDGED").contains(row.status()==null?"":row.status()) && row.errorCode()==null;
            // 为 case SUPPORT_ACTIVE 返回此分支定义的权限、路由、状态或有效性判定。
            case SUPPORT_ACTIVE -> row.id().equals(row.resourceId()) && "SUPPORT_CONVERSATION".equals(row.taskType()) && "ACTIVE".equals(row.status()) && row.errorCode()==null;
            // 为 default 返回此分支定义的权限、路由、状态或有效性判定。
            default -> false;
        };
    }
    // 检查值是否符合正十进制 ID 格式。
    private boolean numeric(String value) { return value!=null && value.matches("[1-9][0-9]{0,19}"); }
    // 构造依赖暂不可用的 API 异常。
    private ApiException unavailable() { return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Dashboard tasks are temporarily unavailable."); }
    // 以不可变记录承载工作台待办任务的 Snapshot，供层间传递或形成快照。
    public record Snapshot(Instant generatedAt,String metric,long total,int page,int size,List<Item> items) { }
    // 以不可变记录承载工作台待办任务的 Item，供层间传递或形成快照。
    public record Item(String id,String resourceId,String taskType,String status,LocalDateTime updatedAt,String errorCode,String route,String warehouseId) { }
}
