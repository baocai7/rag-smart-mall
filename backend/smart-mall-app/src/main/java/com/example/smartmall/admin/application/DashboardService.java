package com.example.smartmall.admin.application;

import com.example.smartmall.admin.domain.DashboardMetric;
import com.example.smartmall.admin.domain.DashboardRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

/** Counts only; roles choose work areas and current database-derived permissions constrain each metric. */
@Service
public class DashboardService {
    private static final Logger LOG = LoggerFactory.getLogger(DashboardService.class);
    private final DashboardRepository repository;
    public DashboardService(DashboardRepository repository) { this.repository = repository; }

    public Snapshot read(CurrentPrincipal actor) {
        if (actor == null || actor.userId() <= 0) throw new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.");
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
        if (requested.isEmpty()) throw new ApiException(ErrorCode.ACCESS_DENIED, "No authorized work area is available.");
        Map<DashboardMetric, Long> counts;
        try {
            counts = repository.counts(requested, actor.userId(), actor.roles().contains("PLATFORM_ADMIN"));
        } catch (DataAccessException ex) {
            LOG.warn("dashboard_counts_unavailable exceptionType={}", ex.getClass().getSimpleName());
            counts = Map.of();
        }
        Map<DashboardMetric, Long> observed = counts;
        List<Metric> metrics = requested.stream().map(metric -> {
            Long value = observed.get(metric);
            return value == null || value < 0
                    ? new Metric(metric.name(), null, "UNAVAILABLE", ErrorCode.DEPENDENCY_UNAVAILABLE.code())
                    : new Metric(metric.name(), value, "AVAILABLE", null);
        }).toList();
        return new Snapshot(Instant.now(), metrics.stream().anyMatch(metric -> metric.count() == null), metrics);
    }

    public record Snapshot(Instant generatedAt, boolean degraded, List<Metric> metrics) { }
    public record Metric(String code, Long count, String status, String errorCode) { }
}
