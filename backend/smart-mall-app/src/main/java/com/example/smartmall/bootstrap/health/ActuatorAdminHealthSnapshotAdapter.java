package com.example.smartmall.bootstrap.health;

import com.example.smartmall.admin.application.AdminHealthSnapshotPort;
import com.example.smartmall.embedding.infrastructure.EmbeddingProperties;
import com.example.smartmall.rag.infrastructure.ChatProperties;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.actuate.health.CompositeHealth;
import org.springframework.boot.actuate.health.HealthComponent;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.stereotype.Component;

@Component
public class ActuatorAdminHealthSnapshotAdapter implements AdminHealthSnapshotPort {

    private final HealthEndpoint healthEndpoint;
    private final ChatProperties chatProperties;
    private final EmbeddingProperties embeddingProperties;
    private final JdbcTemplate jdbc;

    public ActuatorAdminHealthSnapshotAdapter(
            HealthEndpoint healthEndpoint,
            ChatProperties chatProperties,
            EmbeddingProperties embeddingProperties,
            JdbcTemplate jdbc) {
        this.healthEndpoint = healthEndpoint;
        this.chatProperties = chatProperties;
        this.embeddingProperties = embeddingProperties;
        this.jdbc = jdbc;
    }

    @Override
    public boolean mayRead(long actorId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='health:read'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    @Override
    public AdminHealthSnapshot snapshot() {
        HealthComponent aggregate = healthEndpoint.health();
        Map<String, String> components = new LinkedHashMap<>();
        if (aggregate instanceof CompositeHealth composite) {
            composite.getComponents().forEach((name, component) ->
                    components.put(name, statusOf(component)));
        } else {
            components.put("application", statusOf(aggregate));
        }
        Map<String, ModelSnapshot> models = new LinkedHashMap<>();
        models.put("chat", new ModelSnapshot(
                configuredStatus(chatProperties.configured()),
                chatProperties.modelName().isBlank() ? null : chatProperties.modelName(),
                null));
        models.put("embedding", new ModelSnapshot(
                configuredStatus(embeddingProperties.configured()),
                embeddingProperties.modelName(),
                embeddingProperties.dimensions()));
        return new AdminHealthSnapshot(statusOf(aggregate), Map.copyOf(components), Map.copyOf(models));
    }

    @Override
    public AdminTaskSnapshot taskSnapshot() {
        List<QueueSnapshot> queues = jdbc.query(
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
                (resultSet, rowNum) -> new QueueSnapshot(
                        resultSet.getString("queue_name"),
                        resultSet.getLong("pending_count"),
                        resultSet.getLong("failed_count")));
        List<FailedTaskSnapshot> failedTasks = jdbc.query(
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
                (resultSet, rowNum) -> new FailedTaskSnapshot(
                        resultSet.getString("task_id"),
                        resultSet.getString("task_type"),
                        resultSet.getString("target"),
                        safeError(resultSet.getString("error_code")),
                        resultSet.getInt("retry_count"),
                        resultSet.getTimestamp("finished_at") == null
                                ? null : resultSet.getTimestamp("finished_at").toLocalDateTime()));
        return new AdminTaskSnapshot(queues, failedTasks);
    }

    private static String safeError(String errorCode) {
        if (errorCode == null || errorCode.isBlank()) {
            return "任务执行失败。";
        }
        return switch (errorCode) {
            case "EMBEDDING_UNAVAILABLE" -> "Embedding 服务暂不可用。";
            case "INDEX_UNAVAILABLE" -> "搜索索引服务暂不可用。";
            case "MODEL_QUOTA_EXHAUSTED" -> "模型配额已耗尽。";
            case "MODEL_DAILY_CALL_LIMIT" -> "已达到模型每日调用上限。";
            case "WORKER_TIMEOUT" -> "任务执行超时。";
            case "LEASE_EXPIRED" -> "任务租约已过期。";
            case "KNOWLEDGE_SOURCE_DISABLED" -> "知识源已停用。";
            case "MAINTENANCE_FAILED" -> "维护任务执行失败。";
            default -> "任务执行失败，请联系管理员。";
        };
    }

    private static String statusOf(HealthComponent component) {
        return component == null || component.getStatus() == null
                ? "UNKNOWN" : component.getStatus().getCode();
    }

    private static String configuredStatus(boolean configured) {
        return configured ? "CONFIGURED" : "NOT_CONFIGURED";
    }
}
