package com.example.smartmall.auth.domain;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

public interface UserRoleAdministrationRepository {

    boolean mayManage(long actor);

    OptionalLong lockPlatformAdminRole();

    Optional<ManagedUser> lockUser(long userId);

    List<RoleDefinition> findActiveRoles();

    Set<String> findAssignedRoleCodes(long userId);

    List<Long> lockActivePlatformAdminUsers(long platformAdminRoleId);

    void replaceRoles(long userId, List<Long> roleIds, long actorUserId, LocalDateTime assignedAt);

    int revokeRefreshSessions(long userId, LocalDateTime revokedAt);

    void appendRoleChangeAudit(RoleChangeAudit audit);

    record ManagedUser(long id, String status) {
    }

    record RoleDefinition(long id, String code) {
    }

    record RoleChangeAudit(
            String traceId,
            long actorUserId,
            String actorRoleCode,
            long targetUserId,
            Set<String> beforeRoleCodes,
            Set<String> afterRoleCodes,
            LocalDateTime createdAt) {

        public RoleChangeAudit {
            beforeRoleCodes = Set.copyOf(beforeRoleCodes);
            afterRoleCodes = Set.copyOf(afterRoleCodes);
        }
    }
}
