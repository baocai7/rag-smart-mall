package com.example.smartmall.admin.infrastructure;

import com.example.smartmall.admin.domain.*;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcDashboardTaskRepository implements DashboardTaskRepository {
    private final JdbcTemplate jdbc;
    private final org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate namedJdbc;
    public JdbcDashboardTaskRepository(JdbcTemplate jdbc) { this.jdbc=jdbc;this.namedJdbc=new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(jdbc); }
    @Override
    public boolean mayRead(long actor, DashboardMetric metric) {
        if (metric == null) return false;
        return switch (metric) {
            case CATALOG_REVIEW -> granted(actor, "PRODUCT_OPERATOR", Set.of("catalog:manage"));
            case PRODUCT_INDEX_FAILURES -> granted(actor, "PRODUCT_OPERATOR", Set.of("catalog:manage", "index-job:manage"));
            case KNOWLEDGE_INDEX_FAILURES -> granted(actor, "PRODUCT_OPERATOR", Set.of("knowledge:manage", "index-job:manage"));
            case SUPPORT_ACTIVE -> granted(actor, "CUSTOMER_SERVICE", Set.of("cs-conversation:read"));
            case FULFILLMENT_WAITING -> granted(actor, "FULFILLMENT_OPERATOR", Set.of("fulfillment:manage"));
            case PLATFORM_ALERTS -> granted(actor, "PLATFORM_ADMIN", Set.of("health:read", "alert:manage"));
        };
    }
    @Override @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Page findPage(DashboardTaskQuery query) {
        boolean support=query.metric()==DashboardMetric.SUPPORT_ACTIVE;
        // Freeze expiry time once in the same transaction; MySQL NOW is otherwise per statement.
        java.sql.Timestamp asOf=support?jdbc.queryForObject("SELECT UTC_TIMESTAMP(3)",java.sql.Timestamp.class):null;
        if(support && asOf==null) throw new org.springframework.dao.DataRetrievalFailureException("Dashboard snapshot time is unavailable.");
        String fromWhere=DashboardTaskReadSql.fromWhere(query.metric(),support);
        Long total=support?jdbc.queryForObject("SELECT COUNT(*) "+fromWhere,Long.class,asOf)
                :jdbc.queryForObject("SELECT COUNT(*) "+fromWhere,Long.class);
        if(total==null) throw new org.springframework.dao.DataRetrievalFailureException("Dashboard task total is unavailable.");
        boolean review=query.metric()==DashboardMetric.CATALOG_REVIEW;
        boolean alert=query.metric()==DashboardMetric.PLATFORM_ALERTS;
        boolean noError=review || alert || support;
        String resource=noError?"id":query.metric()==DashboardMetric.PRODUCT_INDEX_FAILURES?"product_id":"knowledge_version_id";
        String type=review?"'PRODUCT_REVIEW'":alert?"'PLATFORM_ALERT'":support?"'SUPPORT_CONVERSATION'":"job_type";
        String error=noError?"NULL":"error_code";
        String time=support?"last_message_at":"updated_at";
        String sql="SELECT CAST(id AS CHAR) AS task_id,CAST("+resource+" AS CHAR) AS resource_id,"+type+" AS task_type,status,"+time+" AS updated_at,"+error+" AS safe_error_input "
                +fromWhere+" ORDER BY "+time+" DESC,id DESC LIMIT ? OFFSET ?";
        Object[] args=support?new Object[]{asOf,query.size(),query.offset()}:new Object[]{query.size(),query.offset()};
        var rows=jdbc.query(sql,(rs,n)->new Row(rs.getString("task_id"),rs.getString("resource_id"),rs.getString("task_type"),
                rs.getString("status"),rs.getTimestamp("updated_at").toLocalDateTime(),noError?null:safeError(rs.getString("safe_error_input"))),args);
        return new Page(total,rows);
    }
    @Override @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Page findFulfillmentPage(DashboardTaskQuery query,long userId,boolean allWarehouses) {
        if(query.metric()!=DashboardMetric.FULFILLMENT_WAITING || userId<=0) throw new IllegalArgumentException("Invalid fulfillment task scope.");
        String fromWhere=DashboardTaskReadSql.fulfillmentFromWhere(allWarehouses);
        var params=new org.springframework.jdbc.core.namedparam.MapSqlParameterSource("userId",userId);
        Long total=namedJdbc.queryForObject("SELECT COUNT(*) "+fromWhere,params,Long.class);
        if(total==null) throw new org.springframework.dao.DataRetrievalFailureException("Dashboard task total is unavailable.");
        params.addValue("limit",query.size()).addValue("offset",query.offset());
        var rows=namedJdbc.query("SELECT CONCAT(g.order_id,':',g.warehouse_id) AS task_id,CAST(g.order_id AS CHAR) AS resource_id,"
                +"CAST(g.warehouse_id AS CHAR) AS warehouse_id,o.status,o.paid_at "+fromWhere
                +" ORDER BY o.paid_at ASC,g.order_id ASC,g.warehouse_id ASC LIMIT :limit OFFSET :offset",params,
                (rs,n)->new Row(rs.getString("task_id"),rs.getString("resource_id"),"FULFILLMENT_GROUP",rs.getString("status"),
                        rs.getTimestamp("paid_at").toLocalDateTime(),null,rs.getString("warehouse_id")));
        return new Page(total,rows);
    }
    private static String safeError(String value) { return value!=null && SAFE_ERROR_CODES.contains(value)?value:"INDEX_JOB_FAILED"; }
    private boolean granted(long actor, String role, Set<String> permissions) {
        return Boolean.TRUE.equals(namedJdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                    JOIN sys_user_role ur ON ur.user_id=u.id
                    JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code=:role
                    WHERE u.id=:actor AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                    AND (SELECT COUNT(DISTINCT p.permission_code) FROM sys_user u
                    JOIN sys_user_role ur ON ur.user_id=u.id
                    JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=r.id
                    JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code IN (:permissions)
                    WHERE u.id=:actor AND u.status='ACTIVE' AND u.deleted_at IS NULL)=:needed
                """, new MapSqlParameterSource("actor", actor).addValue("role", role)
                .addValue("permissions", permissions).addValue("needed", permissions.size()), Boolean.class));
    }
}
