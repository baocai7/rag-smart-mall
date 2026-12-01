// 声明工作台指标所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.application;

// 引入 DashboardMetric：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.DashboardMetric;
// 引入 DashboardRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.DashboardRepository;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 Instant：处理业务时间、时区及有效期。
import java.time.Instant;
// 引入 EnumSet：使用集合、可选值、编码及文本工具。
import java.util.EnumSet;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Map：使用集合、可选值、编码及文本工具。
import java.util.Map;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 Logger：记录后台处理或依赖故障的诊断日志。
import org.slf4j.Logger;
// 引入 LoggerFactory：记录后台处理或依赖故障的诊断日志。
import org.slf4j.LoggerFactory;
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

/** Counts only; roles choose work areas and current database-derived permissions constrain each metric. */
// 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
@Service
// 工作台计数：角色声明只提名候选指标，数据库实时权限决定可见范围；计数依赖失败时返回不可用标记，避免误报为零。
public class DashboardService {
    // 约定 LOG：本实现的诊断日志入口。
    private static final Logger LOG = LoggerFactory.getLogger(DashboardService.class);
    // 声明工作台指标数据仓储依赖，由构造器注入后供业务使用。
    private final DashboardRepository repository;
    // 声明当前请求身份提供器依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider principals;
    // 通过构造器接收工作台指标所需依赖，并保存供后续业务调用。
    public DashboardService(DashboardRepository repository, CurrentPrincipalProvider principals) {
        // 保存工作台指标数据仓储依赖或配置，供实例方法复用。
        this.repository = repository;
        // 保存当前请求身份提供器依赖或配置，供实例方法复用。
        this.principals = principals;
    }

    // 声明只读事务，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 读取工作台指标并组织返回快照。
    public Snapshot read(CurrentPrincipal actor) {
        // 若操作者认证主体为空，立即返回或拒绝继续处理。
        if (actor == null || actor.userId() <= 0) throw new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.");
        // 取得解析并校验本次请求的指标列表的结果，保存为身份声明可提名的工作台指标供后续使用。
        EnumSet<DashboardMetric> claimed = requested(actor);
        // 取得从数据库授权中筛出当前仍可读取的工作台指标的结果，保存为经数据库当前授权筛出的指标供后续使用。
        EnumSet<DashboardMetric> allowed = currentlyGranted(actor.userId(), claimed);
        // 若经数据库当前授权筛出的指标中没有记录，立即返回或拒绝继续处理。
        if (allowed.isEmpty()) throw new ApiException(ErrorCode.ACCESS_DENIED, "No authorized work area is available.");
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为最初通过授权的用户 ID供后续使用。
            long authorized = authorize(actor, allowed);
            // 声明各指标计数映射，用于当前请求、记录组件或方法参数传递。
            Map<DashboardMetric, Long> counts;
            // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
            try {
                // 统计s。
                counts = repository.counts(allowed, actor.userId(), actor.roles().contains("PLATFORM_ADMIN"));
            // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
            } catch (DataAccessException ex) {
                // 记录事件标识和诊断参数，供定位后台处理或依赖故障。
                LOG.warn("dashboard_counts_unavailable exceptionType={}", ex.getClass().getSimpleName());
                // 更新各指标计数映射为Map中的of。
                counts = Map.of();
            }
            // 取得各指标计数映射，保存为首次读到的配置或记录供后续使用。
            Map<DashboardMetric, Long> observed = counts;
            // 取得按映射、过滤或排序规则处理后的集合，保存为工作台指标结果列表供后续使用。
            List<Metric> metrics = allowed.stream().map(metric -> {
                // 取得首次读到的配置或记录经 get 处理得到的业务值，保存为当前待校验值供后续使用。
                Long value = observed.get(metric);
                // 返回当前格式、状态、成员或数量检查的布尔判定。
                return value == null || value < 0
                        // 条件成立时采用Metric对象。
                        ? new Metric(metric.name(), null, "UNAVAILABLE", ErrorCode.DEPENDENCY_UNAVAILABLE.code())
                        // 条件不成立时采用Metric对象。
                        : new Metric(metric.name(), value, "AVAILABLE", null);
            // 向上方调用传入当前表达式确定的业务值。
            }).toList();
            // 取得Snapshot对象，保存为工作台指标的读取快照供后续使用。
            Snapshot result = new Snapshot(Instant.now(), metrics.stream().anyMatch(metric -> metric.count() == null), metrics);
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(authorized, allowed);
            // 返回工作台指标的读取快照。
            return result;
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException e) {
            // 以依赖不可用错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Dashboard counts are currently unavailable.");
        }
    }

    /** JWT/work-role claims nominate candidates; only metrics still granted in the current DB survive. */
    // 从数据库授权中筛出当前仍可读取的工作台指标。
    private EnumSet<DashboardMetric> currentlyGranted(long actorId, EnumSet<DashboardMetric> claimed) {
        // 取得EnumSet经 noneOf 处理得到的业务值，保存为经数据库当前授权筛出的指标供后续使用。
        EnumSet<DashboardMetric> allowed = EnumSet.noneOf(DashboardMetric.class);
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 逐项处理身份声明可提名的工作台指标，使每条记录遵循相同业务规则。
            for (DashboardMetric metric : claimed) {
                // 若数据库实时授权检查通过，进入此分支处理。
                if (repository.mayRead(actorId, Set.of(metric))) {
                    // 向经数据库当前授权筛出的指标追加本条数据或绑定参数。
                    allowed.add(metric);
                }
            }
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException e) {
            // 以依赖不可用错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Dashboard counts are currently unavailable.");
        }
        // 返回经数据库当前授权筛出的指标。
        return allowed;
    }

    // 解析并校验本次请求的指标列表。
    private EnumSet<DashboardMetric> requested(CurrentPrincipal actor) {
        // 取得EnumSet经 noneOf 处理得到的业务值，保存为requested供后续使用。
        EnumSet<DashboardMetric> requested = EnumSet.noneOf(DashboardMetric.class);
        // 若值或权限集合满足当前业务允许范围，进入此分支处理。
        if (actor.roles().contains("PRODUCT_OPERATOR")) {
            // 若操作者认证主体经 hasPermission 处理得到的业务值，进入此分支处理。
            if (actor.hasPermission("catalog:manage")) {
                // 向requested追加本条数据或绑定参数。
                requested.add(DashboardMetric.CATALOG_REVIEW);
                // 若按当前业务参数计算或拼接得到的值，进入此分支处理。
                if (actor.hasPermission("index-job:manage")) requested.add(DashboardMetric.PRODUCT_INDEX_FAILURES);
            }
            // 若按当前业务参数计算或拼接得到的值，进入此分支处理。
            if (actor.hasPermission("knowledge:manage") && actor.hasPermission("index-job:manage")) {
                // 向requested追加本条数据或绑定参数。
                requested.add(DashboardMetric.KNOWLEDGE_INDEX_FAILURES);
            }
        }
        // 若值或权限集合满足当前业务允许范围，进入此分支处理。
        if (actor.roles().contains("CUSTOMER_SERVICE") && actor.hasPermission("cs-conversation:read")) {
            // 向requested追加本条数据或绑定参数。
            requested.add(DashboardMetric.SUPPORT_ACTIVE);
        }
        // 若值或权限集合满足当前业务允许范围，进入此分支处理。
        if (actor.roles().contains("FULFILLMENT_OPERATOR") && actor.hasPermission("fulfillment:manage")) {
            // 向requested追加本条数据或绑定参数。
            requested.add(DashboardMetric.FULFILLMENT_WAITING);
        }
        // 若值或权限集合满足当前业务允许范围，进入此分支处理。
        if (actor.roles().contains("PLATFORM_ADMIN") && actor.hasPermission("health:read")) {
            // 向requested追加本条数据或绑定参数。
            requested.add(DashboardMetric.PLATFORM_ALERTS);
        }
        // 返回requested。
        return requested;
    }

    // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
    private long authorize(CurrentPrincipal actor, Set<DashboardMetric> requested) {
        // 取得当前请求的有效认证主体，保存为当前记录或身份供后续使用。
        long current = principals.current().filter(p -> p.userId() > 0)
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        // 若数据库实时授权检查未通过，进入此分支处理。
        if (current != actor.userId() || !repository.mayRead(current, requested)) {
            // 以权限不足错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Current dashboard permission is required.");
        }
        // 返回当前记录或身份。
        return current;
    }

    // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
    private void recheck(long actor, Set<DashboardMetric> requested) {
        // 取得当前请求的有效认证主体，保存为当前记录或身份供后续使用。
        long current = principals.current().filter(p -> p.userId() > 0)
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        // 若数据库实时授权检查未通过，进入此分支处理。
        if (current != actor || !repository.mayRead(current, requested)) {
            // 以权限不足错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Current dashboard permission is required.");
        }
    }

    // 以不可变记录承载工作台指标的 Snapshot，供层间传递或形成快照。
    public record Snapshot(Instant generatedAt, boolean degraded, List<Metric> metrics) { }
    // 以不可变记录承载工作台指标的 Metric，供层间传递或形成快照。
    public record Metric(String code, Long count, String status, String errorCode) { }
}
