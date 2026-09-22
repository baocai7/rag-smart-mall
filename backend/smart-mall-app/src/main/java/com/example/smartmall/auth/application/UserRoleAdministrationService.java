package com.example.smartmall.auth.application;

import com.example.smartmall.auth.domain.UserRoleAdministrationRepository;
import com.example.smartmall.auth.domain.UserRoleAdministrationRepository.ManagedUser;
import com.example.smartmall.auth.domain.UserRoleAdministrationRepository.RoleChangeAudit;
import com.example.smartmall.auth.domain.UserRoleAdministrationRepository.RoleDefinition;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserRoleAdministrationService {

    private static final String ACTIVE = "ACTIVE";
    private static final String PLATFORM_ADMIN = "PLATFORM_ADMIN";

    private final UserRoleAdministrationRepository repository;
    private final RbacService rbacService;
    private final TraceIdGenerator traceIdGenerator;
    private final Clock clock;

    public UserRoleAdministrationService(
            UserRoleAdministrationRepository repository,
            RbacService rbacService,
            TraceIdGenerator traceIdGenerator,
            Clock clock) {
        this.repository = repository;
        this.rbacService = rbacService;
        this.traceIdGenerator = traceIdGenerator;
        this.clock = clock;
    }

    @Transactional
    public UserRoleChangeResult replaceRoles(ReplaceUserRolesCommand command) {
        long platformAdminRoleId = repository.lockPlatformAdminRole()
                .orElseThrow(() -> new IllegalStateException("Required PLATFORM_ADMIN role is unavailable"));
        ManagedUser target = repository.lockUser(command.targetUserId())
                .orElseThrow(() -> new ApiException(
                        ErrorCode.RESOURCE_NOT_FOUND, "User was not found."));

        Map<String, Long> activeRoles = activeRolesByCode();
        Set<String> requestedRoles = sorted(command.roleCodes());
        if (requestedRoles.isEmpty() || !activeRoles.keySet().containsAll(requestedRoles)) {
            throw new ApiException(
                    ErrorCode.BUSINESS_RULE_VIOLATION,
                    "Every requested role must exist and be active.");
        }

        Set<String> beforeRoles = sorted(repository.findAssignedRoleCodes(target.id()));
        if (beforeRoles.equals(requestedRoles)) {
            return new UserRoleChangeResult(target.id(), beforeRoles, false);
        }

        protectLastPlatformAdministrator(
                target, beforeRoles, requestedRoles, platformAdminRoleId);

        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        List<Long> requestedRoleIds = requestedRoles.stream().map(activeRoles::get).toList();
        repository.replaceRoles(target.id(), requestedRoleIds, command.actorUserId(), now);
        repository.revokeRefreshSessions(target.id(), now);
        repository.appendRoleChangeAudit(new RoleChangeAudit(
                TraceContext.currentTraceId().orElseGet(traceIdGenerator::next),
                command.actorUserId(),
                auditRole(command.actorRoles()),
                target.id(),
                beforeRoles,
                requestedRoles,
                now));
        rbacService.invalidateForCommittedChange(target.id());

        return new UserRoleChangeResult(target.id(), requestedRoles, true);
    }

    private Map<String, Long> activeRolesByCode() {
        Map<String, Long> roles = new LinkedHashMap<>();
        for (RoleDefinition role : repository.findActiveRoles()) {
            roles.put(role.code(), role.id());
        }
        return roles;
    }

    private void protectLastPlatformAdministrator(
            ManagedUser target,
            Set<String> beforeRoles,
            Set<String> requestedRoles,
            long platformAdminRoleId) {
        if (!ACTIVE.equals(target.status())
                || !beforeRoles.contains(PLATFORM_ADMIN)
                || requestedRoles.contains(PLATFORM_ADMIN)) {
            return;
        }
        if (repository.lockActivePlatformAdminUsers(platformAdminRoleId).size() <= 1) {
            throw new ApiException(
                    ErrorCode.STATE_CONFLICT,
                    "At least one active platform administrator is required.");
        }
    }

    private String auditRole(Set<String> actorRoles) {
        return actorRoles.contains(PLATFORM_ADMIN)
                ? PLATFORM_ADMIN
                : actorRoles.stream().sorted().findFirst().orElse(null);
    }

    private Set<String> sorted(Set<String> values) {
        return values.stream()
                .sorted(Comparator.naturalOrder())
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }
}
