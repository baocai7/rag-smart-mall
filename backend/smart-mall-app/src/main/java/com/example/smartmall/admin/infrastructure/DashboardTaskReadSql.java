// 声明工作台待办的查询条件与分页 SQL所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.infrastructure;

// 引入 DashboardMetric：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.DashboardMetric;

/** Shared count/list predicates keep the existing B01 metric definitions unchanged. */
// 工作台待办的查询条件与分页 SQL：实现数据库、缓存或密码学等基础设施适配。
final class DashboardTaskReadSql {
    // 通过构造器接收工作台待办的查询条件与分页 SQL所需依赖，并保存供后续业务调用。
    private DashboardTaskReadSql() { }
    // fromWhere。
    static String fromWhere(DashboardMetric metric) { return fromWhere(metric,false); }
    // fromWhere。
    static String fromWhere(DashboardMetric metric,boolean fixedTime) {
        // 按枚举或状态选择相应的业务值，分支涵盖下方支持的类型。
        return switch(metric) {
            // 为 case CATALOG_REVIEW 返回此分支定义的权限、路由、状态或有效性判定。
            case CATALOG_REVIEW -> "FROM mall_product WHERE status='PENDING_REVIEW' AND deleted_at IS NULL";
            // 为 case PRODUCT_INDEX_FAILURES 返回此分支定义的权限、路由、状态或有效性判定。
            case PRODUCT_INDEX_FAILURES -> "FROM ops_index_job WHERE job_type IN ('PRODUCT_UPSERT','PRODUCT_DELETE') AND status='FAILED'";
            // 为 case KNOWLEDGE_INDEX_FAILURES 返回此分支定义的权限、路由、状态或有效性判定。
            case KNOWLEDGE_INDEX_FAILURES -> "FROM ops_index_job WHERE job_type IN ('KNOWLEDGE_INDEX','KNOWLEDGE_DELETE') AND status='FAILED'";
            // 为 case PLATFORM_ALERTS 返回此分支定义的权限、路由、状态或有效性判定。
            case PLATFORM_ALERTS -> "FROM ops_alert_event WHERE status IN ('OPEN','ACKNOWLEDGED')";
            // 为 case SUPPORT_ACTIVE 返回此分支定义的权限、路由、状态或有效性判定。
            case SUPPORT_ACTIVE -> "FROM ai_chat_session WHERE status='ACTIVE' AND deleted_at IS NULL AND (expires_at IS NULL OR expires_at>"+(fixedTime?"?":"UTC_TIMESTAMP(3)")+")";
            // 为 default 返回此分支定义的权限、路由、状态或有效性判定。
            default -> throw new IllegalArgumentException("Unsupported dashboard task metric.");
        };
    }
    // fulfillmentFromWhere。
    static String fulfillmentFromWhere(boolean allWarehouses) {
        // 查询mall_inventory_log、订单、mall_warehouse、mall_order_address、mall_shipment。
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
                // 拼接由实现固定定义的 SQL 片段，业务数据仍通过绑定参数传入。
                + "EXISTS (SELECT 1 FROM sys_user_warehouse uw WHERE uw.user_id=:userId AND uw.warehouse_id=g.warehouse_id))";
    }
    // count。
    static String count(DashboardMetric metric) { return "SELECT COUNT(*) "+fromWhere(metric); }
}
