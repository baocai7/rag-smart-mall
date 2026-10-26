package com.example.smartmall.admin.domain;

/** Bounded task slices for explicitly supported work areas. */
public record DashboardTaskQuery(DashboardMetric metric,int page,int size) {
    public DashboardTaskQuery {
        if(metric==null || !supported(metric) || page<1 || page>200 || size<1 || size>50) {
            throw new IllegalArgumentException("Invalid dashboard task query.");
        }
    }
    public static boolean supported(DashboardMetric metric) {
        return metric==DashboardMetric.CATALOG_REVIEW || metric==DashboardMetric.PRODUCT_INDEX_FAILURES
                || metric==DashboardMetric.KNOWLEDGE_INDEX_FAILURES || metric==DashboardMetric.PLATFORM_ALERTS || metric==DashboardMetric.SUPPORT_ACTIVE || metric==DashboardMetric.FULFILLMENT_WAITING;
    }
    public int offset() { return (page-1)*size; }
}
