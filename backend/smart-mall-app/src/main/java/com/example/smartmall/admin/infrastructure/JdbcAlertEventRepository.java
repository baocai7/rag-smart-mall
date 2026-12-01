// 声明平台告警事件所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.infrastructure;

// 引入 AlertEvent：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AlertEvent;
// 引入 AlertEventRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AlertEventRepository;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 MapSqlParameterSource：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
// 引入 NamedParameterJdbcTemplate：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
// 引入 Repository：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Repository;

// 注册持久化适配器，并使用 Spring 的数据访问异常体系。
@Repository
// 平台告警事件：实现数据库、缓存或密码学等基础设施适配。
public class JdbcAlertEventRepository implements AlertEventRepository {
    // 声明JDBC 数据库访问器依赖，由构造器注入后供业务使用。
    private final NamedParameterJdbcTemplate jdbc;

    // 通过构造器接收平台告警事件所需依赖，并保存供后续业务调用。
    public JdbcAlertEventRepository(NamedParameterJdbcTemplate jdbc) {
        // 保存JDBC 数据库访问器依赖或配置，供实例方法复用。
        this.jdbc = jdbc;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 查询authorizedRole。
    public String findAuthorizedRole(long actorId) {
        // Select only roles that actually grant this permission, never cached/JWT role claims.
        // 查询用户、用户角色关联、角色、角色权限关联、权限；按上限截取结果。
        List<String> roles = jdbc.queryForList("""
                SELECT DISTINCT r.role_code
                  FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='alert:manage'
                 WHERE u.id=:actor AND u.status='ACTIVE' AND u.deleted_at IS NULL
                 ORDER BY CASE WHEN r.role_code='PLATFORM_ADMIN' THEN 0 ELSE 1 END,r.role_code
                 LIMIT 1
                """, new MapSqlParameterSource("actor", actorId), String.class);
        // 返回按映射、过滤或排序规则处理后的集合。
        return roles.stream().findFirst().orElse(null);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // find。
    public List<AlertEvent> find(String status, String severity, String component, int limit) {
        // 取得动态 SQL 或文本缓冲区，保存为动态查询 SQL供后续使用。
        StringBuilder sql = new StringBuilder("SELECT id,alert_code,severity,component,status,metric_value,threshold_value,trace_id,summary,acknowledged_by,acknowledged_at,closed_at,created_at FROM ops_alert_event WHERE 1=1");
        // 取得MapSqlParameterSource对象，保存为SQL 命名参数集合供后续使用。
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("limit", limit);
        // 有筛选值时追加允许的列条件，并将值放入命名绑定参数。
        filter(sql, params, "status", status);
        // 有筛选值时追加允许的列条件，并将值放入命名绑定参数。
        filter(sql, params, "severity", severity);
        // 有筛选值时追加允许的列条件，并将值放入命名绑定参数。
        filter(sql, params, "component", component);
        // 向动态查询 SQL追加经过业务选择的 SQL 条件或文本片段。
        sql.append(" ORDER BY created_at DESC,id DESC LIMIT :limit");
        // 返回平台告警事件对象。
        return jdbc.query(sql.toString(), params, (rs, row) -> new AlertEvent(
                // 传入数据库列 id 的值、数据库列 alert_code 的值、数据库列 severity 的值，按上方方法或记录构造器的参数顺序绑定。
                rs.getLong("id"), rs.getString("alert_code"), rs.getString("severity"),
                // 传入数据库列 component 的值、数据库列 status 的值、数据库列 metric_value 的值，按上方方法或记录构造器的参数顺序绑定。
                rs.getString("component"), rs.getString("status"), rs.getBigDecimal("metric_value"),
                // 传入数据库列 threshold_value 的值、数据库列 trace_id 的值、数据库列 summary 的值，按上方方法或记录构造器的参数顺序绑定。
                rs.getBigDecimal("threshold_value"), rs.getString("trace_id"), rs.getString("summary"),
                // 传入数据库列 acknowledged_by 的值，对应上方调用或结果构造中的参数。
                rs.getObject("acknowledged_by", Long.class),
                // 传入查询结果中的数据库时间戳，对应上方调用或结果构造中的参数。
                rs.getTimestamp("acknowledged_at") == null ? null : rs.getTimestamp("acknowledged_at").toLocalDateTime(),
                // 传入查询结果中的数据库时间戳，对应上方调用或结果构造中的参数。
                rs.getTimestamp("closed_at") == null ? null : rs.getTimestamp("closed_at").toLocalDateTime(),
                // 传入查询结果中的数据库时间戳，对应上方调用或结果构造中的参数。
                rs.getTimestamp("created_at").toLocalDateTime()));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 查询byId。
    public AlertEvent findById(long id) {
        // 取得JDBC 数据库访问器经 query 处理得到的业务值，保存为events供后续使用。
        List<AlertEvent> events = jdbc.query("SELECT id,alert_code,severity,component,status,metric_value,threshold_value,trace_id,summary,acknowledged_by,acknowledged_at,closed_at,created_at FROM ops_alert_event WHERE id=:id",
                // 传入MapSqlParameterSource对象，对应上方调用或结果构造中的参数。
                new MapSqlParameterSource("id", id), (rs, row) -> new AlertEvent(
                        // 传入数据库列 id 的值、数据库列 alert_code 的值、数据库列 severity 的值，按上方方法或记录构造器的参数顺序绑定。
                        rs.getLong("id"), rs.getString("alert_code"), rs.getString("severity"),
                        // 传入数据库列 component 的值、数据库列 status 的值、数据库列 metric_value 的值，按上方方法或记录构造器的参数顺序绑定。
                        rs.getString("component"), rs.getString("status"), rs.getBigDecimal("metric_value"),
                        // 传入数据库列 threshold_value 的值、数据库列 trace_id 的值、数据库列 summary 的值，按上方方法或记录构造器的参数顺序绑定。
                        rs.getBigDecimal("threshold_value"), rs.getString("trace_id"), rs.getString("summary"),
                        // 传入数据库列 acknowledged_by 的值，对应上方调用或结果构造中的参数。
                        rs.getObject("acknowledged_by", Long.class),
                        // 传入查询结果中的数据库时间戳，对应上方调用或结果构造中的参数。
                        rs.getTimestamp("acknowledged_at") == null ? null : rs.getTimestamp("acknowledged_at").toLocalDateTime(),
                        // 传入查询结果中的数据库时间戳，对应上方调用或结果构造中的参数。
                        rs.getTimestamp("closed_at") == null ? null : rs.getTimestamp("closed_at").toLocalDateTime(),
                        // 传入查询结果中的数据库时间戳，对应上方调用或结果构造中的参数。
                        rs.getTimestamp("created_at").toLocalDateTime()));
        // 返回按映射、过滤或排序规则处理后的集合。
        return events.stream().findFirst().orElse(null);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 把仍处于 OPEN 的告警确认为已知，并写入操作者审计。
    public boolean acknowledge(long id, long actorId) {
        // 返回JDBC 数据库访问器经 update 处理得到的业务值。
        return jdbc.update("UPDATE ops_alert_event SET status='ACKNOWLEDGED',acknowledged_by=:actor,acknowledged_at=CURRENT_TIMESTAMP(3) WHERE id=:id AND status='OPEN'",
                // 传入MapSqlParameterSource对象，对应上方调用或结果构造中的参数。
                new MapSqlParameterSource().addValue("id", id).addValue("actor", actorId)) == 1;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 将已确认的告警关闭，并记录审计信息。
    public boolean close(long id) {
        // 返回JDBC 数据库访问器经 update 处理得到的业务值。
        return jdbc.update("UPDATE ops_alert_event SET status='CLOSED',closed_at=CURRENT_TIMESTAMP(3) WHERE id=:id AND status='ACKNOWLEDGED'",
                // 传入MapSqlParameterSource对象，对应上方调用或结果构造中的参数。
                new MapSqlParameterSource("id", id)) == 1;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 追加audit。
    public void appendAudit(long actorId, String roleCode, String traceId, String action, long alertId) {
        // 向审计日志写入记录。
        jdbc.update("INSERT INTO sys_audit_log (id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,before_json,after_json) VALUES (:id,:trace,:actor,:role,:action,'ALERT_EVENT',:target,'SUCCESS',NULL,:after)",
                // 传入MyBatis-Plus 生成的唯一主键，对应上方调用或结果构造中的参数。
                new MapSqlParameterSource().addValue("id", com.baomidou.mybatisplus.core.toolkit.IdWorker.getId())
                        // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                        .addValue("trace", traceId).addValue("actor", actorId).addValue("role", roleCode)
                        // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                        .addValue("action", action).addValue("target", Long.toUnsignedString(alertId))
                        // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                        .addValue("after", "{\"status\":\"" + ("ALERT_ACKNOWLEDGED".equals(action) ? "ACKNOWLEDGED" : "CLOSED") + "\"}"));
    }

    // 有筛选值时追加允许的列条件，并将值放入命名绑定参数。
    private void filter(StringBuilder sql, MapSqlParameterSource params, String column, String value) {
        // 若当前待校验值有值，进入此分支处理。
        if (value != null) {
            // 向动态查询 SQL追加经过业务选择的 SQL 条件或文本片段。
            sql.append(" AND ").append(column).append(" = :").append(column);
            // 传入SQL 命名参数集合经 addValue 处理得到的业务值，对应上方调用或结果构造中的参数。
            params.addValue(column, value);
        }
    }
}
