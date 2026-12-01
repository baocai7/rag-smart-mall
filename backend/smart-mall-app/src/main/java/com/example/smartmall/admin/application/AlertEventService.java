// 声明平台告警事件所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.application;

// 引入 AlertEvent：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AlertEvent;
// 引入 AlertEventRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AlertEventRepository;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 TraceContext：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.trace.TraceContext;
// 引入 TraceIdGenerator：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Locale：使用集合、可选值、编码及文本工具。
import java.util.Locale;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 Service：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Service;
// 引入 DataAccessException：识别数据库访问失败与约束冲突。
import org.springframework.dao.DataAccessException;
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
// 告警服务：限制筛选编码，实时检查操作者权限，以 OPEN→ACKNOWLEDGED→CLOSED 的条件迁移记录确认和关闭审计。
public class AlertEventService {
    // 约定 STATUSES：允许使用的业务状态集合。
    private static final Set<String> STATUSES = Set.of("OPEN", "ACKNOWLEDGED", "CLOSED");
    // 约定 SEVERITIES：允许查询的告警严重程度。
    private static final Set<String> SEVERITIES = Set.of("INFO", "WARNING", "CRITICAL");
    // 约定 COMPONENTS：允许查询的告警组件。
    private static final Set<String> COMPONENTS = Set.of("MYSQL", "REDIS", "ES", "MINIO", "MODEL_API", "MCP", "INDEXER");
    // 声明平台告警事件数据仓储依赖，由构造器注入后供业务使用。
    private final AlertEventRepository repository;
    // 声明链路标识生成器依赖，由构造器注入后供业务使用。
    private final TraceIdGenerator traceIds;
    // 声明当前请求身份提供器依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider principals;

    // 通过构造器接收平台告警事件所需依赖，并保存供后续业务调用。
    public AlertEventService(AlertEventRepository repository, TraceIdGenerator traceIds,
            // 接收当前请求身份提供器，供本方法或记录组件使用。
            CurrentPrincipalProvider principals) {
        // 保存平台告警事件数据仓储依赖或配置，供实例方法复用。
        this.repository = repository;
        // 保存链路标识生成器依赖或配置，供实例方法复用。
        this.traceIds = traceIds;
        // 保存当前请求身份提供器依赖或配置，供实例方法复用。
        this.principals = principals;
    }

    // 声明只读事务，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 读取平台告警事件列表。
    public List<AlertEvent> list(String status, String severity, String component, String limit) {
        // 取得解析并限制告警读取条数的结果，保存为每页条数供后续使用。
        int size = size(limit);
        // 取得将可选筛选值标准化并检查是否属于允许集合的结果，保存为标准化状态条件供后续使用。
        String normalizedStatus = value(status, STATUSES);
        // 取得将可选筛选值标准化并检查是否属于允许集合的结果，保存为标准化严重程度条件供后续使用。
        String normalizedSeverity = value(severity, SEVERITIES);
        // 取得将可选筛选值标准化并检查是否属于允许集合的结果，保存为标准化组件条件供后续使用。
        String normalizedComponent = value(component, COMPONENTS);
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得从当前请求提取有效操作者 ID的结果，保存为操作者 ID供后续使用。
            long actorId = actorId();
            // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
            authorize(actorId);
            // 取得find的结果，保存为events供后续使用。
            List<AlertEvent> events = repository.find(normalizedStatus, normalizedSeverity, normalizedComponent, size);
            // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
            authorize(actorId);
            // 返回events。
            return events;
        // 保留已确定的业务异常和错误码，交给上层统一处理。
        } catch (ApiException e) { throw e; }
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        catch (DataAccessException | TransactionException e) {
            // 以依赖不可用错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Alert list is temporarily unavailable.");
        }
    }

    // 声明事务边界，使用读已提交隔离，限制事务执行时长。
    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 把仍处于 OPEN 的告警确认为已知，并写入操作者审计。
    public AlertEvent acknowledge(long id) {
        // 取得从当前请求提取有效操作者 ID的结果，保存为操作者 ID供后续使用。
        long actorId = actorId();
        // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
        authorize(actorId);
        // 取得读取告警，缺失时先复核权限再返回不存在错误的结果，保存为当前记录或身份供后续使用。
        AlertEvent current = existing(actorId, id);
        // 若把仍处于 OPEN 的告警确认为已知，并写入操作者审计的结果，进入此分支处理。
        if (!"OPEN".equals(current.status()) || !repository.acknowledge(id, actorId)) conflict();
        // 取得读取告警，缺失时先复核权限再返回不存在错误的结果，保存为updated供后续使用。
        AlertEvent updated = existing(actorId, id);
        // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为角色编码供后续使用。
        String role = authorize(actorId);
        // 追加audit。
        repository.appendAudit(actorId, role, traceId(), "ALERT_ACKNOWLEDGED", id);
        // 返回updated。
        return updated;
    }

    // 声明事务边界，使用读已提交隔离，限制事务执行时长。
    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 将已确认的告警关闭，并记录审计信息。
    public AlertEvent close(long id) {
        // 取得从当前请求提取有效操作者 ID的结果，保存为操作者 ID供后续使用。
        long actorId = actorId();
        // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
        authorize(actorId);
        // 取得读取告警，缺失时先复核权限再返回不存在错误的结果，保存为当前记录或身份供后续使用。
        AlertEvent current = existing(actorId, id);
        // 若将已确认的告警关闭，并记录审计信息的结果，进入此分支处理。
        if (!"ACKNOWLEDGED".equals(current.status()) || !repository.close(id)) conflict();
        // 取得读取告警，缺失时先复核权限再返回不存在错误的结果，保存为updated供后续使用。
        AlertEvent updated = existing(actorId, id);
        // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为角色编码供后续使用。
        String role = authorize(actorId);
        // 追加audit。
        repository.appendAudit(actorId, role, traceId(), "ALERT_CLOSED", id);
        // 返回updated。
        return updated;
    }

    // 读取告警，缺失时先复核权限再返回不存在错误。
    private AlertEvent existing(long actorId, long id) {
        // 取得查询byId的结果，保存为告警记录供后续使用。
        AlertEvent event = repository.findById(id);
        // 若告警记录为空，进入此分支处理。
        if (event == null) {
            // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
            authorize(actorId);
            // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Alert event was not found.");
        }
        // 返回告警记录。
        return event;
    }
    // 解析并限制告警读取条数。
    private int size(String limit) {
        // 若读取条数上限为空或文本空白，立即返回或拒绝继续处理。
        if (limit == null || limit.isBlank()) return 50;
        // 声明每页条数，用于当前请求、记录组件或方法参数传递。
        final int size;
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try { size = Integer.parseInt(limit.trim()); } catch (NumberFormatException ex) { throw validation(); }
        // 若数值不在当前业务支持范围内，立即返回或拒绝继续处理。
        if (size < 1 || size > 100) throw validation();
        // 返回每页条数。
        return size;
    }
    // 将可选筛选值标准化并检查是否属于允许集合。
    private String value(String value, Set<String> allowed) {
        // 若当前待校验值为空或文本空白，立即返回或拒绝继续处理。
        if (value == null || value.isBlank()) return null;
        // 取得去除首尾空白后的文本，保存为标准化后的值供后续使用。
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        // 若值或权限集合不符合当前业务允许范围，立即返回或拒绝继续处理。
        if (!allowed.contains(normalized)) throw validation();
        // 返回标准化后的值。
        return normalized;
    }
    // 从当前请求提取有效操作者 ID。
    private long actorId() {
        // 返回当前请求的有效认证主体。
        return principals.current().filter(actor -> actor.userId() > 0).orElseThrow(() ->
                // 传入ApiException 异常对象，对应上方调用或结果构造中的参数。
                new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
    }
    // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
    private String authorize(long actorId) {
        // 声明角色编码，用于当前请求、记录组件或方法参数传递。
        final String role;
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 查询authorizedRole。
            role = repository.findAuthorizedRole(actorId);
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException failure) {
            // 以依赖不可用错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                    "Alert authorization is temporarily unavailable.");
        }
        // 若角色编码为空或文本空白，进入此分支处理。
        if (role == null || role.isBlank()) {
            // 以权限不足错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Alert access is not permitted.");
        }
        // 返回角色编码。
        return role;
    }
    // 复用当前链路 ID；不存在时生成新的链路标识。
    private String traceId() { return TraceContext.currentTraceId().orElseGet(traceIds::next); }
    // 构造状态或版本冲突错误，要求调用方刷新后重试。
    private void conflict() { throw new ApiException(ErrorCode.STATE_CONFLICT, "Alert event state changed; refresh and retry."); }
    // 构造输入参数校验失败错误。
    private ApiException validation() { return new ApiException(ErrorCode.VALIDATION_FAILED, "Alert filters or limit are invalid."); }
}
