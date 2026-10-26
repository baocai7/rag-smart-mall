package com.example.smartmall.admin.infrastructure;

import com.example.smartmall.admin.domain.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcDashboardTaskRepository implements DashboardTaskRepository {
    private final JdbcTemplate jdbc;
    private final org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate namedJdbc;
    public JdbcDashboardTaskRepository(JdbcTemplate jdbc) { this.jdbc=jdbc;this.namedJdbc=new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(jdbc); }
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
}
