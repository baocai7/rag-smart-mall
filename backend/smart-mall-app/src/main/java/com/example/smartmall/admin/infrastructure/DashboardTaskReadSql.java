package com.example.smartmall.admin.infrastructure;

import com.example.smartmall.admin.domain.DashboardMetric;

/** Shared count/list predicates keep the existing B01 metric definitions unchanged. */
final class DashboardTaskReadSql {
    private DashboardTaskReadSql() { }
    static String fromWhere(DashboardMetric metric) { return fromWhere(metric,false); }
    static String fromWhere(DashboardMetric metric,boolean fixedTime) {
        return switch(metric) {
            case CATALOG_REVIEW -> "FROM mall_product WHERE status='PENDING_REVIEW' AND deleted_at IS NULL";
            case PRODUCT_INDEX_FAILURES -> "FROM ops_index_job WHERE job_type IN ('PRODUCT_UPSERT','PRODUCT_DELETE') AND status='FAILED'";
            case KNOWLEDGE_INDEX_FAILURES -> "FROM ops_index_job WHERE job_type IN ('KNOWLEDGE_INDEX','KNOWLEDGE_DELETE') AND status='FAILED'";
            case PLATFORM_ALERTS -> "FROM ops_alert_event WHERE status IN ('OPEN','ACKNOWLEDGED')";
            case SUPPORT_ACTIVE -> "FROM ai_chat_session WHERE status='ACTIVE' AND deleted_at IS NULL AND (expires_at IS NULL OR expires_at>"+(fixedTime?"?":"UTC_TIMESTAMP(3)")+")";
            default -> throw new IllegalArgumentException("Unsupported dashboard task metric.");
        };
    }
    static String fulfillmentFromWhere(boolean allWarehouses) {
        return """
                FROM (
                  SELECT l.order_id,l.warehouse_id FROM mall_inventory_log l
                  JOIN mall_order reserve_order ON reserve_order.id=l.order_id
                  WHERE reserve_order.status IN ('PAID','PICKING') AND reserve_order.paid_at IS NOT NULL
                  GROUP BY l.order_id,l.warehouse_id HAVING SUM(l.delta_reserved)>0
                ) g JOIN mall_order o ON o.id=g.order_id
                JOIN mall_warehouse w ON w.id=g.warehouse_id
                JOIN mall_order_address a ON a.order_id=g.order_id
                WHERE w.status='ENABLED' AND NOT EXISTS
                  (SELECT 1 FROM mall_shipment sh WHERE sh.order_id=g.order_id AND sh.warehouse_id=g.warehouse_id)
                """ + " AND (" + (allWarehouses ? """
                EXISTS (SELECT 1 FROM sys_user scope_user
                  JOIN sys_user_role scope_assignment ON scope_assignment.user_id=scope_user.id
                  JOIN sys_role scope_role ON scope_role.id=scope_assignment.role_id
                  WHERE scope_user.id=:userId AND scope_user.status='ACTIVE' AND scope_user.deleted_at IS NULL
                    AND scope_role.status='ACTIVE' AND scope_role.role_code='PLATFORM_ADMIN') OR
                """ : "")
                + "EXISTS (SELECT 1 FROM sys_user_warehouse uw WHERE uw.user_id=:userId AND uw.warehouse_id=g.warehouse_id))";
    }
    static String count(DashboardMetric metric) { return "SELECT COUNT(*) "+fromWhere(metric); }
}
