package com.example.smartmall.admin.domain;

import java.util.Map;
import java.util.Set;

public interface DashboardRepository {
    boolean mayRead(long actor, Set<DashboardMetric> requested);
    Map<DashboardMetric, Long> counts(Set<DashboardMetric> requested, long userId, boolean allWarehouses);
}
