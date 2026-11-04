package com.example.smartmall.auth.application;

import com.example.smartmall.auth.domain.UserRoleAdministrationRepository;
import com.example.smartmall.auth.domain.UserRoleAdministrationRepository.ManagedUser;
import com.example.smartmall.auth.domain.UserRoleAdministrationRepository.RoleChangeAudit;
import com.example.smartmall.auth.domain.UserRoleAdministrationRepository.RoleDefinition;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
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
import java.util.regex.Pattern;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserRoleAdministrationService {

    private static final String ACTIVE = "ACTIVE";
    private static final String PLATFORM_ADMIN = "PLATFORM_ADMIN";
    private static final Pattern ROLE_CODE = Pattern.compile("[A-Z][A-Z0-9_]{0,31}");

    private final UserRoleAdministrationRepository repository;
    private final RbacService rbacService;
    private final TraceIdGenerator traceIdGenerator;
    private final Clock clock;
    private final CurrentPrincipalProvider principals;

    public UserRoleAdministrationService(
            UserRoleAdministrationRepository repository,
            RbacService rbacService,
            TraceIdGenerator traceIdGenerator,
            Clock clock,
            CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.rbacService = rbacService;
        this.traceIdGenerator = traceIdGenerator;
        this.clock = clock;
        this.principals = principals;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public UserRoleChangeResult replaceRoles(ReplaceUserRolesCommand command) {
        if (command.targetUserId() <= 0) {
            throw validation("userId must be a positive integer.");
        }
        Set<String> requestedRoles = normalizeRoleCodes(command.roleCodes());
        long actor = authorize();
        if (actor != command.actorUserId()) {
            throw denied();
        }
        long platformAdminRoleId = repository.lockPlatformAdminRole()
                .orElseThrow(() -> new IllegalStateException("Required PLATFORM_ADMIN role is unavailable"));
        ManagedUser target = repository.lockUser(command.targetUserId()).orElse(null);
        if (target == null) {
            recheck(actor);
            throw notFound();
        }

        Map<String, Long> activeRoles = activeRolesByCode();
        if (!activeRoles.keySet().containsAll(requestedRoles)) {
            recheck(actor);
            throw business("Every requested role must exist and be active.");
        }

        Set<String> beforeRoles = sorted(repository.findAssignedRoleCodes(target.id()));
        if (beforeRoles.equals(requestedRoles)) {
            recheck(actor);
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
        recheck(actor);
        rbacService.invalidateForCommittedChange(target.id());
        return new UserRoleChangeResult(target.id(), requestedRoles, true);
    }

    private Set<String> normalizeRoleCodes(Set<String> roleCodes) {
        if (roleCodes == null || roleCodes.isEmpty()) {
            throw validation("roleCodes must not be empty.");
        }
        if (roleCodes.size() > 20) {
            throw validation("roleCodes must contain at most 20 values.");
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String code : roleCodes) {
            if (code == null || !ROLE_CODE.matcher(code).matches()) {
                throw validation("roleCodes must match [A-Z][A-Z0-9_]{0,31}.");
            }
            normalized.add(code);
        }
        return Set.copyOf(normalized);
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
            throw conflict("At least one active platform administrator is required.");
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

    private long authorize() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        try {
            if (!repository.mayManage(actor)) {
                throw denied();
            }
            return actor;
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current RBAC management permission is required.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "RBAC administration is currently unavailable.");
    }

    private ApiException notFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "User was not found.");
    }

    private ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }

    private ApiException business(String message) {
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
