package com.example.smartmall.admin.domain;

import java.util.Map;
import java.util.Set;

public interface DashboardRepository {
    Map<DashboardMetric, Long> counts(Set<DashboardMetric> requested, long userId, boolean allWarehouses);
}
