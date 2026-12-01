// 声明 com.example.smartmall.bootstrap.health 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.bootstrap.health;

// 引入 AdminHealthSnapshotPort，用于项目内模块类型。
import com.example.smartmall.admin.application.AdminHealthSnapshotPort;
// 引入 EmbeddingProperties，用于项目内模块类型。
import com.example.smartmall.embedding.infrastructure.EmbeddingProperties;
// 引入 ChatProperties，用于项目内模块类型。
import com.example.smartmall.rag.infrastructure.ChatProperties;
// 引入 LinkedHashMap，用于集合、空值包装或通用工具。
import java.util.LinkedHashMap;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 Map，用于集合、空值包装或通用工具。
import java.util.Map;
// 引入 JdbcTemplate，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 CompositeHealth，用于Spring 框架组件与集成接口。
import org.springframework.boot.actuate.health.CompositeHealth;
// 引入 HealthComponent，用于Spring 框架组件与集成接口。
import org.springframework.boot.actuate.health.HealthComponent;
// 引入 HealthEndpoint，用于Spring 框架组件与集成接口。
import org.springframework.boot.actuate.health.HealthEndpoint;
// 引入 Component，用于Spring 框架组件与集成接口。
import org.springframework.stereotype.Component;

// 将当前类型注册为 Spring 管理的组件。
@Component
// 把 Actuator 健康状态、模型配置状态及后台任务队列转换为管理端可展示的脱敏快照。
public class ActuatorAdminHealthSnapshotAdapter implements AdminHealthSnapshotPort {

    // 保存Actuator健康端点（HealthEndpoint）；由构造器或依赖注入提供。
    private final HealthEndpoint healthEndpoint;
    // 保存聊天模型部署配置（ChatProperties）；由构造器或依赖注入提供。
    private final ChatProperties chatProperties;
    // 保存向量模型部署配置（EmbeddingProperties）；由构造器或依赖注入提供。
    private final EmbeddingProperties embeddingProperties;
    // 保存数据库查询模板（JdbcTemplate）；由构造器或依赖注入提供。
    private final JdbcTemplate jdbc;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public ActuatorAdminHealthSnapshotAdapter(
            // 接收Actuator健康端点参数（HealthEndpoint），供当前方法处理。
            HealthEndpoint healthEndpoint,
            // 接收聊天模型部署配置参数（ChatProperties），供当前方法处理。
            ChatProperties chatProperties,
            // 接收向量模型部署配置参数（EmbeddingProperties），供当前方法处理。
            EmbeddingProperties embeddingProperties,
            // 接收数据库查询模板参数（JdbcTemplate），供当前方法处理。
            JdbcTemplate jdbc) {
        // 保存Actuator健康端点，供当前对象后续方法使用。
        this.healthEndpoint = healthEndpoint;
        // 保存聊天模型部署配置，供当前对象后续方法使用。
        this.chatProperties = chatProperties;
        // 保存向量模型部署配置，供当前对象后续方法使用。
        this.embeddingProperties = embeddingProperties;
        // 保存数据库查询模板，供当前对象后续方法使用。
        this.jdbc = jdbc;
    }

    // 实现或覆盖父类型约定的方法，签名由编译器检查。
    @Override
    // 从当前数据库检查健康读取权限，而不只依赖认证缓存。
    public boolean mayRead(long actorId) {
        // 返回 `Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM sys_user u\n JOIN sys_user_role ur ON ur…`，作为当前方法的处理结果。
        // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
        // 该语句涉及的数据表：sys_user、sys_user_role、sys_role、sys_role_permission、sys_permission。
        // SELECT：选择需要返回的列或聚合结果，详细表达式见字符串。
        // JOIN：关联相应业务表或最新记录，详细表达式见字符串。
        // WHERE：限定有效记录及参数指定的范围，详细表达式见字符串。
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='health:read'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    // 实现或覆盖父类型约定的方法，签名由编译器检查。
    @Override
    // 读取 Actuator 总体及组件状态，并添加模型是否配置的状态，不暴露具体密钥和端点配置值。
    public AdminHealthSnapshot snapshot() {
        // 计算aggregate（HealthComponent）：`healthEndpoint.health()`。
        HealthComponent aggregate = healthEndpoint.health();
        // 创建components（Map<String, String>），初始化参数见当前表达式。
        Map<String, String> components = new LinkedHashMap<>();
        // 根据 `aggregate instanceof CompositeHealth composite` 决定是否执行此分支。
        if (aggregate instanceof CompositeHealth composite) {
            // 通过 `composite.getComponents().forEach((name, component) ->` 完成当前依赖调用或数据转换。
            composite.getComponents().forEach((name, component) ->
                    // 向components写入键 name，对应值来自 statusOf(component。
                    components.put(name, statusOf(component)));
        // 前一条件未满足时进入此分支，按下方逻辑处理剩余情况。
        } else {
            // 向components写入键 "application"，对应值来自 statusOf(aggregate。
            components.put("application", statusOf(aggregate));
        }
        // 创建models（Map<String, ModelSnapshot>），初始化参数见当前表达式。
        Map<String, ModelSnapshot> models = new LinkedHashMap<>();
        // 向models写入键 "chat"，对应值来自 new ModelSnapshot(。
        models.put("chat", new ModelSnapshot(
                // 把是否配置映射为 CONFIGURED 或 NOT_CONFIGURED。
                configuredStatus(chatProperties.configured()),
                // 通过 `chatProperties.modelName().isBlank() ? null : chatProperties.modelName(),` 完成当前依赖调用或数据转换。
                chatProperties.modelName().isBlank() ? null : chatProperties.modelName(),
                // 将 `null))` 作为当前调用的后续参数传入。
                null));
        // 向models写入键 "embedding"，对应值来自 new ModelSnapshot(。
        models.put("embedding", new ModelSnapshot(
                // 把是否配置映射为 CONFIGURED 或 NOT_CONFIGURED。
                configuredStatus(embeddingProperties.configured()),
                // 通过 `embeddingProperties.modelName(),` 完成当前依赖调用或数据转换。
                embeddingProperties.modelName(),
                // 通过 `embeddingProperties.dimensions()))` 完成当前依赖调用或数据转换。
                embeddingProperties.dimensions()));
        // 创建并返回 AdminHealthSnapshot 结果，字段值由当前表达式给出。
        return new AdminHealthSnapshot(statusOf(aggregate), Map.copyOf(components), Map.copyOf(models));
    }

    // 实现或覆盖父类型约定的方法，签名由编译器检查。
    @Override
    // 聚合后台索引与 outbox 队列数量，读取最近失败任务并将诊断信息转换为允许展示的错误说明。
    public AdminTaskSnapshot taskSnapshot() {
        // 执行数据库查询，将行映射结果保存到queues。
        List<QueueSnapshot> queues = jdbc.query(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
                // 该语句涉及的数据表：ops_index_job、ops_outbox_event、ops_maintenance_job。
                // SELECT：选择需要返回的列或聚合结果，详细表达式见字符串。
                // CASE：按分支把数据库状态映射为查询字段，详细表达式见字符串。
                // GROUP BY：按维度聚合数据，详细表达式见字符串。
                // ORDER BY：指定结果顺序，详细表达式见字符串。
                """
                SELECT queue_name, SUM(pending_count) AS pending_count, SUM(failed_count) AS failed_count
                  FROM (
                    SELECT 'index-jobs' AS queue_name,
                           SUM(CASE WHEN status IN ('PENDING', 'RUNNING', 'RETRY_WAIT') THEN 1 ELSE 0 END) AS pending_count,
                           SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END) AS failed_count
                      FROM ops_index_job
                    UNION ALL
                    SELECT 'outbox-events' AS queue_name,
                           SUM(CASE WHEN status IN ('NEW', 'PROCESSING', 'RETRY_WAIT') THEN 1 ELSE 0 END),
                           SUM(CASE WHEN status = 'DEAD' THEN 1 ELSE 0 END)
                      FROM ops_outbox_event
                    UNION ALL
                    SELECT 'maintenance-jobs' AS queue_name,
                           SUM(CASE WHEN status IN ('PENDING', 'RUNNING') THEN 1 ELSE 0 END),
                           SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END)
                      FROM ops_maintenance_job
                  ) queues
                 GROUP BY queue_name
                 ORDER BY queue_name
                """,
                // 通过 `(resultSet, rowNum) -> new QueueSnapshot(` 完成当前依赖调用或数据转换。
                (resultSet, rowNum) -> new QueueSnapshot(
                        // 通过 `resultSet.getString("queue_name"),` 完成当前依赖调用或数据转换。
                        resultSet.getString("queue_name"),
                        // 通过 `resultSet.getLong("pending_count"),` 完成当前依赖调用或数据转换。
                        resultSet.getLong("pending_count"),
                        // 通过 `resultSet.getLong("failed_count")))` 完成当前依赖调用或数据转换。
                        resultSet.getLong("failed_count")));
        // 执行数据库查询，将行映射结果保存到failedTasks。
        List<FailedTaskSnapshot> failedTasks = jdbc.query(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
                // 该语句涉及的数据表：ops_index_job、ops_outbox_event、ops_maintenance_job。
                // SELECT：选择需要返回的列或聚合结果，详细表达式见字符串。
                // WHERE：限定有效记录及参数指定的范围，详细表达式见字符串。
                // ORDER BY：指定结果顺序，详细表达式见字符串。
                // LIMIT：限制返回数量，详细表达式见字符串。
                """
                SELECT CAST(id AS CHAR) AS task_id, job_type AS task_type,
                       COALESCE(CAST(product_id AS CHAR), CAST(knowledge_version_id AS CHAR), job_no) AS target,
                       error_code, retry_count, finished_at
                  FROM ops_index_job
                 WHERE status = 'FAILED'
                UNION ALL
                SELECT CAST(id AS CHAR), CONCAT('OUTBOX_', event_type),
                       CONCAT(aggregate_type, ':', CAST(aggregate_id AS CHAR)),
                       last_error, retry_count, processed_at
                  FROM ops_outbox_event
                 WHERE status = 'DEAD'
                UNION ALL
                SELECT CAST(id AS CHAR), job_type, job_no, 'MAINTENANCE_FAILED', 0, finished_at
                  FROM ops_maintenance_job
                 WHERE status = 'FAILED'
                 ORDER BY finished_at DESC, task_id DESC
                 LIMIT 100
                """,
                // 通过 `(resultSet, rowNum) -> new FailedTaskSnapshot(` 完成当前依赖调用或数据转换。
                (resultSet, rowNum) -> new FailedTaskSnapshot(
                        // 通过 `resultSet.getString("task_id"),` 完成当前依赖调用或数据转换。
                        resultSet.getString("task_id"),
                        // 通过 `resultSet.getString("task_type"),` 完成当前依赖调用或数据转换。
                        resultSet.getString("task_type"),
                        // 通过 `resultSet.getString("target"),` 完成当前依赖调用或数据转换。
                        resultSet.getString("target"),
                        // 将原始失败码转换为允许展示的简短错误说明，未知值使用通用说明。
                        safeError(resultSet.getString("error_code")),
                        // 通过 `resultSet.getInt("retry_count"),` 完成当前依赖调用或数据转换。
                        resultSet.getInt("retry_count"),
                        // 通过 `resultSet.getTimestamp("finished_at") == null` 完成当前依赖调用或数据转换。
                        resultSet.getTimestamp("finished_at") == null
                                // 通过 `? null : resultSet.getTimestamp("finished_at").toLocalDateTime()))` 完成当前依赖调用或数据转换。
                                ? null : resultSet.getTimestamp("finished_at").toLocalDateTime()));
        // 创建并返回 AdminTaskSnapshot 结果，字段值由当前表达式给出。
        return new AdminTaskSnapshot(queues, failedTasks);
    }

    // 将原始失败码转换为允许展示的简短错误说明，未知值使用通用说明。
    private static String safeError(String errorCode) {
        // 根据 errorCode == null || errorCode是空白文本 决定是否执行此分支。
        if (errorCode == null || errorCode.isBlank()) {
            // 返回 `"\ u4efb\ u52a1\ u6267\ u884c\ u5931\ u8d25\ u3002"`，作为当前方法的处理结果。
            return "任务执行失败。";
        }
        // 返回 `switch (errorCode) { case "EMBEDDING_UNAVAILABLE" -> yield "Embedding \ u670d\ u52a1\ u6682\ u4e0d\ u53ef\ u7528\ u3…`，作为当前方法的处理结果。
        return switch (errorCode) {
            // 匹配 "EMBEDDING_UNAVAILABLE" 这一组枚举值，并采用对应分支结果。
            case "EMBEDDING_UNAVAILABLE" -> "Embedding 服务暂不可用。";
            // 匹配 "INDEX_UNAVAILABLE" 这一组枚举值，并采用对应分支结果。
            case "INDEX_UNAVAILABLE" -> "搜索索引服务暂不可用。";
            // 匹配 "MODEL_QUOTA_EXHAUSTED" 这一组枚举值，并采用对应分支结果。
            case "MODEL_QUOTA_EXHAUSTED" -> "模型配额已耗尽。";
            // 匹配 "MODEL_DAILY_CALL_LIMIT" 这一组枚举值，并采用对应分支结果。
            case "MODEL_DAILY_CALL_LIMIT" -> "已达到模型每日调用上限。";
            // 匹配 "WORKER_TIMEOUT" 这一组枚举值，并采用对应分支结果。
            case "WORKER_TIMEOUT" -> "任务执行超时。";
            // 匹配 "LEASE_EXPIRED" 这一组枚举值，并采用对应分支结果。
            case "LEASE_EXPIRED" -> "任务租约已过期。";
            // 匹配 "KNOWLEDGE_SOURCE_DISABLED" 这一组枚举值，并采用对应分支结果。
            case "KNOWLEDGE_SOURCE_DISABLED" -> "知识源已停用。";
            // 匹配 "MAINTENANCE_FAILED" 这一组枚举值，并采用对应分支结果。
            case "MAINTENANCE_FAILED" -> "维护任务执行失败。";
            // 处理未被前面 case 覆盖的情况。
            default -> "任务执行失败，请联系管理员。";
        };
    }

    // 从健康组件提取状态，缺少组件或状态时返回 UNKNOWN。
    private static String statusOf(HealthComponent component) {
        // 返回条件判断结果：`component == null || component.getStatus() == null ? "UNKNOWN" : component.getStatus().getCode()`。
        return component == null || component.getStatus() == null
                // 通过 `? "UNKNOWN" : component.getStatus().getCode()` 完成当前依赖调用或数据转换。
                ? "UNKNOWN" : component.getStatus().getCode();
    }

    // 把是否配置映射为 CONFIGURED 或 NOT_CONFIGURED。
    private static String configuredStatus(boolean configured) {
        // 返回 `configured ? "CONFIGURED" : "NOT_CONFIGURED"`，作为当前方法的处理结果。
        return configured ? "CONFIGURED" : "NOT_CONFIGURED";
    }
}
