// 声明用户角色管理所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 OptionalLong：使用集合、可选值、编码及文本工具。
import java.util.OptionalLong;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;

// 定义用户角色管理端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface UserRoleAdministrationRepository {

    // 按数据库中当前用户、角色及权限关系核实管理权限。
    boolean mayManage(long actor);

    // 加锁读取platformAdminRole。
    OptionalLong lockPlatformAdminRole();

    // 加锁读取用户数据。
    Optional<ManagedUser> lockUser(long userId);

    // 查询有效角色编码到 ID 的映射。
    List<RoleDefinition> findActiveRoles();

    // 查询assignedRoleCodes。
    Set<String> findAssignedRoleCodes(long userId);

    // 加锁读取activePlatformAdminUsers。
    List<Long> lockActivePlatformAdminUsers(long platformAdminRoleId);

    // 替换角色集合。
    void replaceRoles(long userId, List<Long> roleIds, long actorUserId, LocalDateTime assignedAt);

    // revokeRefreshSessions。
    int revokeRefreshSessions(long userId, LocalDateTime revokedAt);

    // 追加roleChangeAudit。
    void appendRoleChangeAudit(RoleChangeAudit audit);

    // 以不可变记录承载用户角色管理的 ManagedUser，供层间传递或形成快照。
    record ManagedUser(long id, String status) {
    }

    // 以不可变记录承载用户角色管理的 RoleDefinition，供层间传递或形成快照。
    record RoleDefinition(long id, String code) {
    }

    // 以不可变记录承载用户角色管理的 RoleChangeAudit，供层间传递或形成快照。
    record RoleChangeAudit(
            // 接收请求链路标识，供本方法或记录组件使用。
            String traceId,
            // 接收操作者用户 ID，供本方法或记录组件使用。
            long actorUserId,
            // 接收审计采用的操作者角色编码，供本方法或记录组件使用。
            String actorRoleCode,
            // 接收待管理用户 ID，供本方法或记录组件使用。
            long targetUserId,
            // 接收beforeRoleCodes，供本方法或记录组件使用。
            Set<String> beforeRoleCodes,
            // 接收afterRoleCodes，供本方法或记录组件使用。
            Set<String> afterRoleCodes,
            // 接收记录创建时间，供本方法或记录组件使用。
            LocalDateTime createdAt) {

        // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
        public RoleChangeAudit {
            // 更新beforeRoleCodes为集合的不可变副本，防止外部修改快照。
            beforeRoleCodes = Set.copyOf(beforeRoleCodes);
            // 更新afterRoleCodes为集合的不可变副本，防止外部修改快照。
            afterRoleCodes = Set.copyOf(afterRoleCodes);
        }
    }
}
