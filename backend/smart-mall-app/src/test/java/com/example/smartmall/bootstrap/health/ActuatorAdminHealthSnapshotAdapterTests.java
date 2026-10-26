package com.example.smartmall.bootstrap.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.smartmall.admin.application.AdminHealthSnapshotPort;
import com.example.smartmall.embedding.infrastructure.EmbeddingProperties;
import com.example.smartmall.rag.infrastructure.ChatProperties;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.CompositeHealth;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.boot.actuate.health.Status;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class ActuatorAdminHealthSnapshotAdapterTests {

    @Test
    void mapsActuatorComponentsAndOnlyNonSecretModelConfiguration() {
        HealthEndpoint endpoint = mock(HealthEndpoint.class);
        CompositeHealth aggregate = mock(CompositeHealth.class);
        when(endpoint.health()).thenReturn(aggregate);
        when(aggregate.getStatus()).thenReturn(Status.DOWN);
        when(aggregate.getComponents()).thenReturn(Map.of(
                "db", Health.up().build(), "redis", Health.down().build()));
        ChatProperties chat = new ChatProperties(
                "https://chat.example", "chat-secret", "chat-model", Duration.ofSeconds(5), 1, 512, 0.2);
        EmbeddingProperties embedding = new EmbeddingProperties(
                "https://embedding.example", "embedding-secret", "embedding-model", 768,
                Duration.ofSeconds(5), 10, 1);

        AdminHealthSnapshotPort.AdminHealthSnapshot snapshot = adapter(endpoint, chat, embedding, mock(JdbcTemplate.class))
                .snapshot();

        assertThat(snapshot.status()).isEqualTo("DOWN");
        assertThat(snapshot.components()).containsEntry("db", "UP").containsEntry("redis", "DOWN");
        assertThat(snapshot.models()).containsEntry("chat",
                new AdminHealthSnapshotPort.ModelSnapshot("CONFIGURED", "chat-model", null));
        assertThat(snapshot.models()).containsEntry("embedding",
                new AdminHealthSnapshotPort.ModelSnapshot("CONFIGURED", "embedding-model", 768));
        assertThat(snapshot.toString()).doesNotContain("chat-secret", "embedding-secret", "https://");
    }

    @Test
    void mapsTaskQueuesAndSanitizesFailedTaskErrors() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AtomicReference<String> failedTaskSql = new AtomicReference<>();
        when(jdbc.query(anyString(), any(RowMapper.class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            @SuppressWarnings("unchecked")
            RowMapper<Object> mapper = invocation.getArgument(1);
            ResultSet row = mock(ResultSet.class);
            if (sql.contains("queue_name")) {
                when(row.getString("queue_name")).thenReturn("index-jobs");
                when(row.getLong("pending_count")).thenReturn(3L);
                when(row.getLong("failed_count")).thenReturn(2L);
            } else {
                when(row.getString("task_id")).thenReturn("18446744073709551615");
                when(row.getString("task_type")).thenReturn("KNOWLEDGE_INDEX");
                when(row.getString("target")).thenReturn("42");
                when(row.getString("error_code")).thenReturn("MODEL_QUOTA_EXHAUSTED api-key=do-not-leak");
                when(row.getInt("retry_count")).thenReturn(4);
                when(row.getTimestamp("finished_at")).thenReturn(Timestamp.valueOf(LocalDateTime.parse("2026-10-20T10:00:00")));
                failedTaskSql.set(sql);
            }
            return List.of(mapper.mapRow(row, 0));
        });

        AdminHealthSnapshotPort.AdminTaskSnapshot tasks = adapter(
                mock(HealthEndpoint.class), new ChatProperties(), new EmbeddingProperties(), jdbc).taskSnapshot();

        assertThat(tasks.queues()).containsExactly(new AdminHealthSnapshotPort.QueueSnapshot("index-jobs", 3, 2));
        assertThat(tasks.failedTasks()).containsExactly(new AdminHealthSnapshotPort.FailedTaskSnapshot(
                "18446744073709551615", "KNOWLEDGE_INDEX", "42", "任务执行失败，请联系管理员。", 4,
                LocalDateTime.parse("2026-10-20T10:00:00")));
        assertThat(failedTaskSql.get()).contains("FROM ops_outbox_event", "status = 'DEAD'", "processed_at");
        assertThat(tasks.toString()).doesNotContain("do-not-leak", "api-key");
    }

    @Test
    void mapsDeadOutboxEventsIntoFailedTaskDetails() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(RowMapper.class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            @SuppressWarnings("unchecked")
            RowMapper<Object> mapper = invocation.getArgument(1);
            ResultSet row = mock(ResultSet.class);
            if (sql.contains("queue_name")) {
                when(row.getString("queue_name")).thenReturn("outbox-events");
                when(row.getLong("pending_count")).thenReturn(0L);
                when(row.getLong("failed_count")).thenReturn(1L);
            } else {
                when(row.getString("task_id")).thenReturn("88070001");
                when(row.getString("task_type")).thenReturn("OUTBOX_PRODUCT_UPSERT");
                when(row.getString("target")).thenReturn("PRODUCT:77");
                when(row.getString("error_code")).thenReturn("INDEX_UNAVAILABLE");
                when(row.getInt("retry_count")).thenReturn(3);
                when(row.getTimestamp("finished_at"))
                        .thenReturn(Timestamp.valueOf(LocalDateTime.parse("2026-10-20T11:00:00")));
            }
            return List.of(mapper.mapRow(row, 0));
        });

        AdminHealthSnapshotPort.AdminTaskSnapshot tasks = adapter(
                mock(HealthEndpoint.class), new ChatProperties(), new EmbeddingProperties(), jdbc).taskSnapshot();

        assertThat(tasks.queues()).containsExactly(new AdminHealthSnapshotPort.QueueSnapshot("outbox-events", 0, 1));
        assertThat(tasks.failedTasks()).containsExactly(new AdminHealthSnapshotPort.FailedTaskSnapshot(
                "88070001", "OUTBOX_PRODUCT_UPSERT", "PRODUCT:77", "搜索索引服务暂不可用。", 3,
                LocalDateTime.parse("2026-10-20T11:00:00")));
    }

    @Test
    void mapsNullActuatorComponentStatusToUnknown() {
        HealthEndpoint endpoint = mock(HealthEndpoint.class);
        when(endpoint.health()).thenReturn(null);

        AdminHealthSnapshotPort.AdminHealthSnapshot snapshot = adapter(
                endpoint, new ChatProperties(), new EmbeddingProperties(), mock(JdbcTemplate.class)).snapshot();

        assertThat(snapshot.status()).isEqualTo("UNKNOWN");
        assertThat(snapshot.components()).containsEntry("application", "UNKNOWN");
        assertThat(snapshot.models().get("chat").status()).isEqualTo("NOT_CONFIGURED");
        assertThat(snapshot.models().get("embedding").status()).isEqualTo("NOT_CONFIGURED");
    }

    private static ActuatorAdminHealthSnapshotAdapter adapter(
            HealthEndpoint endpoint, ChatProperties chat, EmbeddingProperties embedding, JdbcTemplate jdbc) {
        return new ActuatorAdminHealthSnapshotAdapter(endpoint, chat, embedding, jdbc);
    }
}
