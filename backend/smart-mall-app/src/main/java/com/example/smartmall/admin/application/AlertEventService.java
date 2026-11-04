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
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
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

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public List<AlertEvent> list(String status, String severity, String component, String limit) {
        int size = size(limit);
        String normalizedStatus = value(status, STATUSES);
        String normalizedSeverity = value(severity, SEVERITIES);
        String normalizedComponent = value(component, COMPONENTS);
        try {
            long actorId = actorId();
            authorize(actorId);
            List<AlertEvent> events = repository.find(normalizedStatus, normalizedSeverity, normalizedComponent, size);
            authorize(actorId);
            return events;
        } catch (ApiException e) { throw e; }
        catch (DataAccessException | TransactionException e) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Alert list is temporarily unavailable.");
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 5)
    public AlertEvent acknowledge(long id) {
        long actorId = actorId();
        authorize(actorId);
        AlertEvent current = existing(actorId, id);
        if (!"OPEN".equals(current.status()) || !repository.acknowledge(id, actorId)) conflict();
        AlertEvent updated = existing(actorId, id);
        String role = authorize(actorId);
        repository.appendAudit(actorId, role, traceId(), "ALERT_ACKNOWLEDGED", id);
        return updated;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 5)
    public AlertEvent close(long id) {
        long actorId = actorId();
        authorize(actorId);
        AlertEvent current = existing(actorId, id);
        if (!"ACKNOWLEDGED".equals(current.status()) || !repository.close(id)) conflict();
        AlertEvent updated = existing(actorId, id);
        String role = authorize(actorId);
        repository.appendAudit(actorId, role, traceId(), "ALERT_CLOSED", id);
        return updated;
    }

    private AlertEvent existing(long actorId, long id) {
        AlertEvent event = repository.findById(id);
        if (event == null) {
            authorize(actorId);
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Alert event was not found.");
        }
        return event;
    }
    private int size(String limit) {
        if (limit == null || limit.isBlank()) return 50;
        final int size;
        try { size = Integer.parseInt(limit.trim()); } catch (NumberFormatException ex) { throw validation(); }
        if (size < 1 || size > 100) throw validation();
        return size;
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
