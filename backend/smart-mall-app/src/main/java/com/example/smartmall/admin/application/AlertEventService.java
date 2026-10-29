package com.example.smartmall.admin.application;

import com.example.smartmall.admin.domain.AlertEvent;
import com.example.smartmall.admin.domain.AlertEventRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AlertEventService {
    private static final Set<String> STATUSES = Set.of("OPEN", "ACKNOWLEDGED", "CLOSED");
    private static final Set<String> SEVERITIES = Set.of("INFO", "WARNING", "CRITICAL");
    private static final Set<String> COMPONENTS = Set.of("MYSQL", "REDIS", "ES", "MINIO", "MODEL_API", "MCP", "INDEXER");
    private final AlertEventRepository repository;
    private final TraceIdGenerator traceIds;
    private final CurrentPrincipalProvider principals;

    public AlertEventService(AlertEventRepository repository, TraceIdGenerator traceIds,
            CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.traceIds = traceIds;
        this.principals = principals;
    }

    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public List<AlertEvent> list(String status, String severity, String component, String limit) {
        long actorId = actorId();
        authorize(actorId);
        int size = 50;
        if (limit != null && !limit.isBlank()) {
            try { size = Integer.parseInt(limit.trim()); } catch (NumberFormatException ex) { throw validation(); }
            if (size < 1 || size > 100) throw validation();
        }
        List<AlertEvent> events = repository.find(value(status, STATUSES), value(severity, SEVERITIES), value(component, COMPONENTS), size);
        authorize(actorId);
        return events;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 5)
    public AlertEvent acknowledge(long id) {
        long actorId = actorId();
        authorize(actorId);
        AlertEvent current = existing(id);
        if (!"OPEN".equals(current.status()) || !repository.acknowledge(id, actorId)) conflict();
        AlertEvent updated = existing(id);
        String role = authorize(actorId);
        repository.appendAudit(actorId, role, traceId(), "ALERT_ACKNOWLEDGED", id);
        return updated;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 5)
    public AlertEvent close(long id) {
        long actorId = actorId();
        authorize(actorId);
        AlertEvent current = existing(id);
        if (!"ACKNOWLEDGED".equals(current.status()) || !repository.close(id)) conflict();
        AlertEvent updated = existing(id);
        String role = authorize(actorId);
        repository.appendAudit(actorId, role, traceId(), "ALERT_CLOSED", id);
        return updated;
    }

    private AlertEvent existing(long id) {
        AlertEvent event = repository.findById(id);
        if (event == null) throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Alert event was not found.");
        return event;
    }
    private String value(String value, Set<String> allowed) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) throw validation();
        return normalized;
    }
    private long actorId() {
        return principals.current().filter(actor -> actor.userId() > 0).orElseThrow(() ->
                new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
    }
    private String authorize(long actorId) {
        final String role;
        try {
            role = repository.findAuthorizedRole(actorId);
        } catch (DataAccessException failure) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "Alert authorization is temporarily unavailable.");
        }
        if (role == null || role.isBlank()) {
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Alert access is not permitted.");
        }
        return role;
    }
    private String traceId() { return TraceContext.currentTraceId().orElseGet(traceIds::next); }
    private void conflict() { throw new ApiException(ErrorCode.STATE_CONFLICT, "Alert event state changed; refresh and retry."); }
    private ApiException validation() { return new ApiException(ErrorCode.VALIDATION_FAILED, "Alert filters or limit are invalid."); }
}
