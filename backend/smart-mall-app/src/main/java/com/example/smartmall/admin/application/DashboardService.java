package com.example.smartmall.admin.application;

import com.example.smartmall.admin.domain.DashboardMetric;
import com.example.smartmall.admin.domain.DashboardRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Counts only; roles choose work areas and current database-derived permissions constrain each metric. */
@Service
public class DashboardService {
    private static final Logger LOG = LoggerFactory.getLogger(DashboardService.class);
    private final DashboardRepository repository;
    private final CurrentPrincipalProvider principals;
    public DashboardService(DashboardRepository repository, CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.principals = principals;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public Snapshot read(CurrentPrincipal actor) {
        if (actor == null || actor.userId() <= 0) throw new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.");
        EnumSet<DashboardMetric> claimed = requested(actor);
        EnumSet<DashboardMetric> allowed = currentlyGranted(actor.userId(), claimed);
        if (allowed.isEmpty()) throw new ApiException(ErrorCode.ACCESS_DENIED, "No authorized work area is available.");
        try {
            long authorized = authorize(actor, allowed);
            Map<DashboardMetric, Long> counts;
            try {
                counts = repository.counts(allowed, actor.userId(), actor.roles().contains("PLATFORM_ADMIN"));
            } catch (DataAccessException ex) {
                LOG.warn("dashboard_counts_unavailable exceptionType={}", ex.getClass().getSimpleName());
                counts = Map.of();
            }
            Map<DashboardMetric, Long> observed = counts;
            List<Metric> metrics = allowed.stream().map(metric -> {
                Long value = observed.get(metric);
                return value == null || value < 0
                        ? new Metric(metric.name(), null, "UNAVAILABLE", ErrorCode.DEPENDENCY_UNAVAILABLE.code())
                        : new Metric(metric.name(), value, "AVAILABLE", null);
            }).toList();
            Snapshot result = new Snapshot(Instant.now(), metrics.stream().anyMatch(metric -> metric.count() == null), metrics);
            recheck(authorized, allowed);
            return result;
        } catch (DataAccessException | TransactionException e) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Dashboard counts are currently unavailable.");
        }
    }

    /** JWT/work-role claims nominate candidates; only metrics still granted in the current DB survive. */
    private EnumSet<DashboardMetric> currentlyGranted(long actorId, EnumSet<DashboardMetric> claimed) {
        EnumSet<DashboardMetric> allowed = EnumSet.noneOf(DashboardMetric.class);
        try {
            for (DashboardMetric metric : claimed) {
                if (repository.mayRead(actorId, Set.of(metric))) {
                    allowed.add(metric);
                }
            }
        } catch (DataAccessException | TransactionException e) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Dashboard counts are currently unavailable.");
        }
        return allowed;
    }

    private EnumSet<DashboardMetric> requested(CurrentPrincipal actor) {
        EnumSet<DashboardMetric> requested = EnumSet.noneOf(DashboardMetric.class);
        if (actor.roles().contains("PRODUCT_OPERATOR")) {
            if (actor.hasPermission("catalog:manage")) {
                requested.add(DashboardMetric.CATALOG_REVIEW);
                if (actor.hasPermission("index-job:manage")) requested.add(DashboardMetric.PRODUCT_INDEX_FAILURES);
            }
            if (actor.hasPermission("knowledge:manage") && actor.hasPermission("index-job:manage")) {
                requested.add(DashboardMetric.KNOWLEDGE_INDEX_FAILURES);
            }
        }
        if (actor.roles().contains("CUSTOMER_SERVICE") && actor.hasPermission("cs-conversation:read")) {
            requested.add(DashboardMetric.SUPPORT_ACTIVE);
        }
        if (actor.roles().contains("FULFILLMENT_OPERATOR") && actor.hasPermission("fulfillment:manage")) {
            requested.add(DashboardMetric.FULFILLMENT_WAITING);
        }
        if (actor.roles().contains("PLATFORM_ADMIN") && actor.hasPermission("health:read")) {
            requested.add(DashboardMetric.PLATFORM_ALERTS);
        }
        return requested;
    }

    private long authorize(CurrentPrincipal actor, Set<DashboardMetric> requested) {
        long current = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        if (current != actor.userId() || !repository.mayRead(current, requested)) {
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Current dashboard permission is required.");
        }
        return current;
    }

    private void recheck(long actor, Set<DashboardMetric> requested) {
        long current = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        if (current != actor || !repository.mayRead(current, requested)) {
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Current dashboard permission is required.");
        }
    }

    public record Snapshot(Instant generatedAt, boolean degraded, List<Metric> metrics) { }
    public record Metric(String code, Long count, String status, String errorCode) { }
}
