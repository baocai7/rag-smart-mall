// 声明工作台待办任务所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.infrastructure;

// 引入 *：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.*;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 JdbcTemplate：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 MapSqlParameterSource：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
// 引入 Repository：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Repository;
// 引入 Isolation：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Isolation;
// 引入 Transactional：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Transactional;

// 注册持久化适配器，并使用 Spring 的数据访问异常体系。
@Repository
// 工作台待办任务：实现数据库、缓存或密码学等基础设施适配。
public class JdbcDashboardTaskRepository implements DashboardTaskRepository {
    // 声明JDBC 数据库访问器依赖，由构造器注入后供业务使用。
    private final JdbcTemplate jdbc;
    // 声明namedJdbc依赖，由构造器注入后供业务使用。
    private final org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate namedJdbc;
    // 通过构造器接收工作台待办任务所需依赖，并保存供后续业务调用。
    public JdbcDashboardTaskRepository(JdbcTemplate jdbc) { this.jdbc=jdbc;this.namedJdbc=new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(jdbc); }
    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 核实当前数据库授权是否允许读取。
    public boolean mayRead(long actor, DashboardMetric metric) {
        // 若工作台指标类型为空，立即返回或拒绝继续处理。
        if (metric == null) return false;
        // 按枚举或状态选择相应的业务值，分支涵盖下方支持的类型。
        return switch (metric) {
            // 为 case CATALOG_REVIEW 返回此分支定义的权限、路由、状态或有效性判定。
            case CATALOG_REVIEW -> granted(actor, "PRODUCT_OPERATOR", Set.of("catalog:manage"));
            // 为 case PRODUCT_INDEX_FAILURES 返回此分支定义的权限、路由、状态或有效性判定。
            case PRODUCT_INDEX_FAILURES -> granted(actor, "PRODUCT_OPERATOR", Set.of("catalog:manage", "index-job:manage"));
            // 为 case KNOWLEDGE_INDEX_FAILURES 返回此分支定义的权限、路由、状态或有效性判定。
            case KNOWLEDGE_INDEX_FAILURES -> granted(actor, "PRODUCT_OPERATOR", Set.of("knowledge:manage", "index-job:manage"));
            // 为 case SUPPORT_ACTIVE 返回此分支定义的权限、路由、状态或有效性判定。
            case SUPPORT_ACTIVE -> granted(actor, "CUSTOMER_SERVICE", Set.of("cs-conversation:read"));
            // 为 case FULFILLMENT_WAITING 返回此分支定义的权限、路由、状态或有效性判定。
            case FULFILLMENT_WAITING -> granted(actor, "FULFILLMENT_OPERATOR", Set.of("fulfillment:manage"));
            // 为 case PLATFORM_ALERTS 返回此分支定义的权限、路由、状态或有效性判定。
            case PLATFORM_ALERTS -> granted(actor, "PLATFORM_ADMIN", Set.of("health:read", "alert:manage"));
        };
    }
    // 声明只读事务。
    @Override @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    // 按筛选条件查询总数和当前页数据。
    public Page findPage(DashboardTaskQuery query) {
        // 取得已校验的查询条件经 metric 处理得到的业务值，保存为support供后续使用。
        boolean support=query.metric()==DashboardMetric.SUPPORT_ACTIVE;
        // Freeze expiry time once in the same transaction; MySQL NOW is otherwise per statement.
        // 取得根据support选择JDBC 数据库访问器经 queryForObject 处理得到的业务值或空值，保存为asOf供后续使用。
        java.sql.Timestamp asOf=support?jdbc.queryForObject("SELECT UTC_TIMESTAMP(3)",java.sql.Timestamp.class):null;
        // 若当前表达式确定的业务值，立即返回或拒绝继续处理。
        if(support && asOf==null) throw new org.springframework.dao.DataRetrievalFailureException("Dashboard snapshot time is unavailable.");
        // 取得工作台待办的查询条件与分页 SQL经 fromWhere 处理得到的业务值，保存为复用的 FROM 与 WHERE SQL 片段供后续使用。
        String fromWhere=DashboardTaskReadSql.fromWhere(query.metric(),support);
        // 取得按当前业务参数计算或拼接得到的值，保存为匹配记录总数供后续使用。
        Long total=support?jdbc.queryForObject("SELECT COUNT(*) "+fromWhere,Long.class,asOf)
                // 传入目标 Java 类型，供数据库列转换、反射检查或模拟依赖匹配使用。
                :jdbc.queryForObject("SELECT COUNT(*) "+fromWhere,Long.class);
        // 若匹配记录总数为空，立即返回或拒绝继续处理。
        if(total==null) throw new org.springframework.dao.DataRetrievalFailureException("Dashboard task total is unavailable.");
        // 取得已校验的查询条件经 metric 处理得到的业务值，保存为review供后续使用。
        boolean review=query.metric()==DashboardMetric.CATALOG_REVIEW;
        // 取得已校验的查询条件经 metric 处理得到的业务值，保存为alert供后续使用。
        boolean alert=query.metric()==DashboardMetric.PLATFORM_ALERTS;
        // 取得当前表达式确定的业务值，保存为noError供后续使用。
        boolean noError=review || alert || support;
        // 取得根据noError选择约定的文本或状态常量或根据已校验的查询条件经 metric 处理得到的业务值选择约定的文本或状态常量或约定的文本或状态常量，保存为resource供后续使用。
        String resource=noError?"id":query.metric()==DashboardMetric.PRODUCT_INDEX_FAILURES?"product_id":"knowledge_version_id";
        // 取得根据review选择约定的文本或状态常量或根据alert选择约定的文本或状态常量或根据support选择约定的文本或状态常量或约定的文本或状态常量，保存为type供后续使用。
        String type=review?"'PRODUCT_REVIEW'":alert?"'PLATFORM_ALERT'":support?"'SUPPORT_CONVERSATION'":"job_type";
        // 取得根据noError选择约定的文本或状态常量或约定的文本或状态常量，保存为error供后续使用。
        String error=noError?"NULL":"error_code";
        // 取得根据support选择约定的文本或状态常量或约定的文本或状态常量，保存为排序采用的时间列供后续使用。
        String time=support?"last_message_at":"updated_at";
        // 取得约定的文本或状态常量，保存为动态查询 SQL供后续使用。
        String sql="SELECT CAST(id AS CHAR) AS task_id,CAST("+resource+" AS CHAR) AS resource_id,"+type+" AS task_type,status,"+time+" AS updated_at,"+error+" AS safe_error_input "
                // 拼接由实现固定定义的 SQL 片段，业务数据仍通过绑定参数传入。
                +fromWhere+" ORDER BY "+time+" DESC,id DESC LIMIT ? OFFSET ?";
        // 取得Object对象，保存为SQL 绑定参数列表供后续使用。
        Object[] args=support?new Object[]{asOf,query.size(),query.offset()}:new Object[]{query.size(),query.offset()};
        // 取得Row对象，保存为查询结果集合供后续使用。
        var rows=jdbc.query(sql,(rs,n)->new Row(rs.getString("task_id"),rs.getString("resource_id"),rs.getString("task_type"),
                // 传入数据库列 status 的值、查询结果中的数据库时间戳、数据库列 safe_error_input 的值，按上方方法或记录构造器的参数顺序绑定。
                rs.getString("status"),rs.getTimestamp("updated_at").toLocalDateTime(),noError?null:safeError(rs.getString("safe_error_input"))),args);
        // 构造并返回Page对象，字段按下方实参组织。
        return new Page(total,rows);
    }
    // 声明只读事务。
    @Override @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    // 查询fulfillmentPage。
    public Page findFulfillmentPage(DashboardTaskQuery query,long userId,boolean allWarehouses) {
        // 若已校验的查询条件经 metric 处理得到的业务值，立即返回或拒绝继续处理。
        if(query.metric()!=DashboardMetric.FULFILLMENT_WAITING || userId<=0) throw new IllegalArgumentException("Invalid fulfillment task scope.");
        // 取得工作台待办的查询条件与分页 SQL经 fulfillmentFromWhere 处理得到的业务值，保存为复用的 FROM 与 WHERE SQL 片段供后续使用。
        String fromWhere=DashboardTaskReadSql.fulfillmentFromWhere(allWarehouses);
        // 取得MapSqlParameterSource对象，保存为SQL 命名参数集合供后续使用。
        var params=new org.springframework.jdbc.core.namedparam.MapSqlParameterSource("userId",userId);
        // 取得按当前业务参数计算或拼接得到的值，保存为匹配记录总数供后续使用。
        Long total=namedJdbc.queryForObject("SELECT COUNT(*) "+fromWhere,params,Long.class);
        // 若匹配记录总数为空，立即返回或拒绝继续处理。
        if(total==null) throw new org.springframework.dao.DataRetrievalFailureException("Dashboard task total is unavailable.");
        // 传入集合或文本的实际长度，对应上方调用或结果构造中的参数。
        params.addValue("limit",query.size()).addValue("offset",query.offset());
        // 取得namedJdbc经 query 处理得到的业务值，保存为查询结果集合供后续使用。
        var rows=namedJdbc.query("SELECT CONCAT(g.order_id,':',g.warehouse_id) AS task_id,CAST(g.order_id AS CHAR) AS resource_id,"
                // 续接业务编号、审计 JSON 或知识正文中的固定分隔符和已有值。
                +"CAST(g.warehouse_id AS CHAR) AS warehouse_id,o.status,o.paid_at "+fromWhere
                // 传入按当前业务参数计算或拼接得到的值、SQL 命名参数集合，按上方方法或记录构造器的参数顺序绑定。
                +" ORDER BY o.paid_at ASC,g.order_id ASC,g.warehouse_id ASC LIMIT :limit OFFSET :offset",params,
                // 传入Row对象，对应上方调用或结果构造中的参数。
                (rs,n)->new Row(rs.getString("task_id"),rs.getString("resource_id"),"FULFILLMENT_GROUP",rs.getString("status"),
                        // 传入查询结果中的数据库时间戳、空值、数据库列 warehouse_id 的值，按上方方法或记录构造器的参数顺序绑定。
                        rs.getTimestamp("paid_at").toLocalDateTime(),null,rs.getString("warehouse_id")));
        // 构造并返回Page对象，字段按下方实参组织。
        return new Page(total,rows);
    }
    // safeError。
    private static String safeError(String value) { return value!=null && SAFE_ERROR_CODES.contains(value)?value:"INDEX_JOB_FAILED"; }
    // granted。
    private boolean granted(long actor, String role, Set<String> permissions) {
        // 查询用户、用户角色关联、角色、角色权限关联、权限；以有效用户、角色和权限关系作为实时授权依据。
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
                // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                .addValue("permissions", permissions).addValue("needed", permissions.size()), Boolean.class));
    }
}
