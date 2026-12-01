// 声明用户角色管理所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 UserRoleAdministrationRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserRoleAdministrationRepository;
// 引入 ManagedUser：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserRoleAdministrationRepository.ManagedUser;
// 引入 RoleChangeAudit：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserRoleAdministrationRepository.RoleChangeAudit;
// 引入 RoleDefinition：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserRoleAdministrationRepository.RoleDefinition;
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
// 引入 Clock：处理业务时间、时区及有效期。
import java.time.Clock;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 ZoneOffset：处理业务时间、时区及有效期。
import java.time.ZoneOffset;
// 引入 Comparator：使用集合、可选值、编码及文本工具。
import java.util.Comparator;
// 引入 LinkedHashMap：使用集合、可选值、编码及文本工具。
import java.util.LinkedHashMap;
// 引入 LinkedHashSet：使用集合、可选值、编码及文本工具。
import java.util.LinkedHashSet;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Map：使用集合、可选值、编码及文本工具。
import java.util.Map;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 Pattern：使用集合、可选值、编码及文本工具。
import java.util.regex.Pattern;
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
// 角色管理：锁定平台管理员角色及目标用户，保护最后一名有效管理员，替换角色、撤销刷新会话并在提交后再次清理权限缓存。
public class UserRoleAdministrationService {

    // 约定 ACTIVE：持久化记录的有效状态编码。
    private static final String ACTIVE = "ACTIVE";
    // 约定 PLATFORM_ADMIN：受最后一名管理员保护的角色编码。
    private static final String PLATFORM_ADMIN = "PLATFORM_ADMIN";
    // 约定 ROLE_CODE：角色编码只允许大写字母开头，后续为大写字母、数字或下划线。
    private static final Pattern ROLE_CODE = Pattern.compile("[A-Z][A-Z0-9_]{0,31}");

    // 声明用户角色管理数据仓储依赖，由构造器注入后供业务使用。
    private final UserRoleAdministrationRepository repository;
    // 声明角色权限缓存服务依赖，由构造器注入后供业务使用。
    private final RbacService rbacService;
    // 声明链路标识生成器依赖，由构造器注入后供业务使用。
    private final TraceIdGenerator traceIdGenerator;
    // 声明可注入时钟依赖，由构造器注入后供业务使用。
    private final Clock clock;
    // 声明当前请求身份提供器依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider principals;

    // 通过构造器接收用户角色管理所需依赖，并保存供后续业务调用。
    public UserRoleAdministrationService(
            // 接收用户角色管理数据仓储，供本方法或记录组件使用。
            UserRoleAdministrationRepository repository,
            // 接收角色权限缓存服务，供本方法或记录组件使用。
            RbacService rbacService,
            // 接收链路标识生成器，供本方法或记录组件使用。
            TraceIdGenerator traceIdGenerator,
            // 接收可注入时钟，供本方法或记录组件使用。
            Clock clock,
            // 接收当前请求身份提供器，供本方法或记录组件使用。
            CurrentPrincipalProvider principals) {
        // 保存用户角色管理数据仓储依赖或配置，供实例方法复用。
        this.repository = repository;
        // 保存角色权限缓存服务依赖或配置，供实例方法复用。
        this.rbacService = rbacService;
        // 保存链路标识生成器依赖或配置，供实例方法复用。
        this.traceIdGenerator = traceIdGenerator;
        // 保存可注入时钟依赖或配置，供实例方法复用。
        this.clock = clock;
        // 保存当前请求身份提供器依赖或配置，供实例方法复用。
        this.principals = principals;
    }

    // 声明事务边界，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 替换角色集合。
    public UserRoleChangeResult replaceRoles(ReplaceUserRolesCommand command) {
        // 若当前数据与业务边界比较所得的判定，进入此分支处理。
        if (command.targetUserId() <= 0) {
            // 构造输入参数校验失败错误。
            throw validation("userId must be a positive integer.");
        }
        // 取得校验角色集合非空、数量和编码格式，并去重的结果，保存为请求中的新角色集合供后续使用。
        Set<String> requestedRoles = normalizeRoleCodes(command.roleCodes());
        // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为通过授权的操作者 ID供后续使用。
        long actor = authorize();
        // 若身份与最初授权的操作者不一致，进入此分支处理。
        if (actor != command.actorUserId()) {
            // 构造当前业务权限不足的 API 异常。
            throw denied();
        }
        // 取得加锁读取platformAdminRole的结果，保存为平台管理员角色 ID供后续使用。
        long platformAdminRoleId = repository.lockPlatformAdminRole()
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(() -> new IllegalStateException("Required PLATFORM_ADMIN role is unavailable"));
        // 取得加锁读取用户数据的结果，保存为目标记录供后续使用。
        ManagedUser target = repository.lockUser(command.targetUserId()).orElse(null);
        // 若目标记录为空，进入此分支处理。
        if (target == null) {
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 构造目标资源不存在错误。
            throw notFound();
        }

        // 取得建立有效角色编码到角色主键的映射的结果，保存为有效角色编码到 ID 的映射供后续使用。
        Map<String, Long> activeRoles = activeRolesByCode();
        // 若值或权限集合不符合当前业务允许范围，进入此分支处理。
        if (!activeRoles.keySet().containsAll(requestedRoles)) {
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 构造业务规则不允许此操作的错误。
            throw business("Every requested role must exist and be active.");
        }

        // 取得查询assignedRoleCodes的结果，保存为修改前的角色集合供后续使用。
        Set<String> beforeRoles = sorted(repository.findAssignedRoleCodes(target.id()));
        // 角色集合没有变化时直接返回 changed=false，不重复写角色、审计或撤销会话。
        if (beforeRoles.equals(requestedRoles)) {
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 构造并返回用户角色变更结果对象，字段按下方实参组织。
            return new UserRoleChangeResult(target.id(), beforeRoles, false);
        }

        // 锁定并检查仍有效的平台管理员，禁止移除最后一名管理员。
        protectLastPlatformAdministrator(
                // 传入目标记录、修改前的角色集合、请求中的新角色集合、平台管理员角色 ID，按上方方法或记录构造器的参数顺序绑定。
                target, beforeRoles, requestedRoles, platformAdminRoleId);

        // 取得按 UTC 转换的业务时间，保存为当前 UTC 时间供后续使用。
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        // 取得按映射、过滤或排序规则处理后的集合，保存为新角色集合对应的数据库主键供后续使用。
        List<Long> requestedRoleIds = requestedRoles.stream().map(activeRoles::get).toList();
        // 替换角色集合。
        repository.replaceRoles(target.id(), requestedRoleIds, command.actorUserId(), now);
        // 撤销目标用户的刷新会话，避免原角色对应会话继续刷新；访问权限另由实时授权和缓存失效处理。
        repository.revokeRefreshSessions(target.id(), now);
        // 追加roleChangeAudit。
        repository.appendRoleChangeAudit(new RoleChangeAudit(
                // 传入TraceContext经 currentTraceId 处理得到的业务值，对应上方调用或结果构造中的参数。
                TraceContext.currentTraceId().orElseGet(traceIdGenerator::next),
                // 传入应用层操作命令中的操作者用户 ID，对应上方调用或结果构造中的参数。
                command.actorUserId(),
                // 传入从操作者角色中选取审计记录使用的角色编码的结果，对应上方调用或结果构造中的参数。
                auditRole(command.actorRoles()),
                // 传入目标记录中的记录 ID，对应上方调用或结果构造中的参数。
                target.id(),
                // 传入修改前的角色集合，对应上方调用或结果构造中的参数。
                beforeRoles,
                // 传入请求中的新角色集合，对应上方调用或结果构造中的参数。
                requestedRoles,
                // 传入当前 UTC 时间，对应上方调用或结果构造中的参数。
                now));
        // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
        recheck(actor);
        // 在当前阶段和数据库提交后分别清理目标用户权限缓存，使角色变更对后续鉴权可见。
        rbacService.invalidateForCommittedChange(target.id());
        // 构造并返回用户角色变更结果对象，字段按下方实参组织。
        return new UserRoleChangeResult(target.id(), requestedRoles, true);
    }

    // 校验角色集合非空、数量和编码格式，并去重。
    private Set<String> normalizeRoleCodes(Set<String> roleCodes) {
        // 若角色编码集合为空，进入此分支处理。
        if (roleCodes == null || roleCodes.isEmpty()) {
            // 构造输入参数校验失败错误。
            throw validation("roleCodes must not be empty.");
        }
        // 若数据长度、数量或结构不符合当前约束，进入此分支处理。
        if (roleCodes.size() > 20) {
            // 构造输入参数校验失败错误。
            throw validation("roleCodes must contain at most 20 values.");
        }
        // 取得去重并保留顺序的集合，保存为标准化后的值供后续使用。
        Set<String> normalized = new LinkedHashSet<>();
        // 逐项处理角色编码集合，使每条记录遵循相同业务规则。
        for (String code : roleCodes) {
            // 若业务编码为空，进入此分支处理。
            if (code == null || !ROLE_CODE.matcher(code).matches()) {
                // 构造输入参数校验失败错误。
                throw validation("roleCodes must match [A-Z][A-Z0-9_]{0,31}.");
            }
            // 向标准化后的值追加本条数据或绑定参数。
            normalized.add(code);
        }
        // 返回集合的不可变副本，防止外部修改快照。
        return Set.copyOf(normalized);
    }

    // 建立有效角色编码到角色主键的映射。
    private Map<String, Long> activeRolesByCode() {
        // 取得保留插入顺序的映射，保存为角色集合供后续使用。
        Map<String, Long> roles = new LinkedHashMap<>();
        // 逐项处理查询有效角色编码到 ID 的映射的结果，使每条记录遵循相同业务规则。
        for (RoleDefinition role : repository.findActiveRoles()) {
            // 向角色集合建立键与业务值的对应关系。
            roles.put(role.code(), role.id());
        }
        // 返回角色集合。
        return roles;
    }

    // 锁定并检查仍有效的平台管理员，禁止移除最后一名管理员。
    private void protectLastPlatformAdministrator(
            // 接收目标记录，供本方法或记录组件使用。
            ManagedUser target,
            // 接收修改前的角色集合，供本方法或记录组件使用。
            Set<String> beforeRoles,
            // 接收请求中的新角色集合，供本方法或记录组件使用。
            Set<String> requestedRoles,
            // 接收平台管理员角色 ID，供本方法或记录组件使用。
            long platformAdminRoleId) {
        // 若记录状态不满足当前操作要求，进入此分支处理。
        if (!ACTIVE.equals(target.status())
                // 继续以或组合条件：值或权限集合不符合当前业务允许范围。
                || !beforeRoles.contains(PLATFORM_ADMIN)
                // 继续以或组合条件：值或权限集合满足当前业务允许范围。
                || requestedRoles.contains(PLATFORM_ADMIN)) {
            // 当前条件下无需后续处理，直接结束本次调用。
            return;
        }
        // 若数据长度、数量或结构不符合当前约束，进入此分支处理。
        if (repository.lockActivePlatformAdminUsers(platformAdminRoleId).size() <= 1) {
            // 构造状态或版本冲突错误，要求调用方刷新后重试。
            throw conflict("At least one active platform administrator is required.");
        }
    }

    // 从操作者角色中选取审计记录使用的角色编码。
    private String auditRole(Set<String> actorRoles) {
        // 返回当前格式、状态、成员或数量检查的布尔判定。
        return actorRoles.contains(PLATFORM_ADMIN)
                // 条件成立时采用PLATFORM_ADMIN。
                ? PLATFORM_ADMIN
                // 条件不成立时采用按映射、过滤或排序规则处理后的集合。
                : actorRoles.stream().sorted().findFirst().orElse(null);
    }

    // 按字典顺序生成稳定的角色集合。
    private Set<String> sorted(Set<String> values) {
        // 返回按映射、过滤或排序规则处理后的集合。
        return values.stream()
                // 按稳定顺序排列结果。
                .sorted(Comparator.naturalOrder())
                // 将流结果收集为指定集合。
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }

    // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
    private long authorize() {
        // 取得当前请求的有效认证主体，保存为通过授权的操作者 ID供后续使用。
        long actor = principals.current().filter(p -> p.userId() > 0)
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                // 从已确认有效的认证主体取得用户 ID。
                .userId();
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 若数据库实时授权检查未通过，进入此分支处理。
            if (!repository.mayManage(actor)) {
                // 构造当前业务权限不足的 API 异常。
                throw denied();
            }
            // 返回通过授权的操作者 ID。
            return actor;
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 构造依赖暂不可用的 API 异常。
            throw unavailable();
        }
    }

    // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
    private void recheck(long actor) {
        // 若身份与最初授权的操作者不一致，进入此分支处理。
        if (authorize() != actor) {
            // 构造当前业务权限不足的 API 异常。
            throw denied();
        }
    }

    // 构造当前业务权限不足的 API 异常。
    private ApiException denied() {
        // 返回权限不足错误对应的异常对象。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current RBAC management permission is required.");
    }

    // 构造依赖暂不可用的 API 异常。
    private ApiException unavailable() {
        // 返回依赖不可用错误对应的异常对象。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "RBAC administration is currently unavailable.");
    }

    // 构造目标资源不存在错误。
    private ApiException notFound() {
        // 返回资源不存在错误对应的异常对象。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "User was not found.");
    }

    // 构造状态或版本冲突错误，要求调用方刷新后重试。
    private ApiException conflict(String message) {
        // 返回状态或版本冲突错误对应的异常对象。
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }

    // 构造业务规则不允许此操作的错误。
    private ApiException business(String message) {
        // 返回业务规则错误对应的异常对象。
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }

    // 构造输入参数校验失败错误。
    private ApiException validation(String message) {
        // 返回参数校验失败错误对应的异常对象。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
