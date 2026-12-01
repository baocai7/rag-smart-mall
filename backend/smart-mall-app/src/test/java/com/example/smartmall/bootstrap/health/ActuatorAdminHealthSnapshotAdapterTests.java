// 声明 com.example.smartmall.bootstrap.health 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.bootstrap.health;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;
// 静态引入 any，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.ArgumentMatchers.any;
// 静态引入 anyString，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.ArgumentMatchers.anyString;
// 静态引入 mock，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.mock;
// 静态引入 when，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.when;

// 引入 AdminHealthSnapshotPort，用于项目内模块类型。
import com.example.smartmall.admin.application.AdminHealthSnapshotPort;
// 引入 EmbeddingProperties，用于项目内模块类型。
import com.example.smartmall.embedding.infrastructure.EmbeddingProperties;
// 引入 ChatProperties，用于项目内模块类型。
import com.example.smartmall.rag.infrastructure.ChatProperties;
// 引入 ResultSet，用于JDBC 数据库接口。
import java.sql.ResultSet;
// 引入 Timestamp，用于JDBC 数据库接口。
import java.sql.Timestamp;
// 引入 Duration，用于时间表示与可替换时钟。
import java.time.Duration;
// 引入 LocalDateTime，用于时间表示与可替换时钟。
import java.time.LocalDateTime;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 Map，用于集合、空值包装或通用工具。
import java.util.Map;
// 引入 AtomicReference，用于集合、空值包装或通用工具。
import java.util.concurrent.atomic.AtomicReference;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 CompositeHealth，用于Spring 框架组件与集成接口。
import org.springframework.boot.actuate.health.CompositeHealth;
// 引入 Health，用于Spring 框架组件与集成接口。
import org.springframework.boot.actuate.health.Health;
// 引入 HealthEndpoint，用于Spring 框架组件与集成接口。
import org.springframework.boot.actuate.health.HealthEndpoint;
// 引入 Status，用于Spring 框架组件与集成接口。
import org.springframework.boot.actuate.health.Status;
// 引入 JdbcTemplate，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 RowMapper，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.core.RowMapper;

// 验证 ActuatorAdminHealthSnapshotAdapter 的实现、边界和失败处理；下方用例给出具体场景。
class ActuatorAdminHealthSnapshotAdapterTests {

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证健康快照映射组件状态，并且只展示不含秘密的模型配置状态。
    void mapsActuatorComponentsAndOnlyNonSecretModelConfiguration() {
        // 创建endpoint的模拟依赖，供测试控制返回值和检查调用。
        HealthEndpoint endpoint = mock(HealthEndpoint.class);
        // 创建aggregate的模拟依赖，供测试控制返回值和检查调用。
        CompositeHealth aggregate = mock(CompositeHealth.class);
        // 配置依赖桩返回指定结果：when(endpoint.health()).thenReturn(aggregate)。
        when(endpoint.health()).thenReturn(aggregate);
        // 配置依赖桩返回指定结果：when(aggregate.getStatus()).thenReturn(Status.DOWN)。
        when(aggregate.getStatus()).thenReturn(Status.DOWN);
        // 配置依赖桩返回指定结果：when(aggregate.getComponents()).thenReturn(Map.of(。
        when(aggregate.getComponents()).thenReturn(Map.of(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "db", Health.up().build(), "redis", Health.down().build()));
        // 创建chat（ChatProperties），初始化参数见当前表达式。
        ChatProperties chat = new ChatProperties(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "https://chat.example", "chat-secret", "chat-model", Duration.ofSeconds(5), 1, 512, 0.2);
        // 创建向量（EmbeddingProperties），初始化参数见当前表达式。
        EmbeddingProperties embedding = new EmbeddingProperties(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "https://embedding.example", "embedding-secret", "embedding-model", 768,
                // 通过 `Duration.ofSeconds(5), 10, 1)` 完成当前依赖调用或数据转换。
                Duration.ofSeconds(5), 10, 1);

        // 创建快照的模拟依赖，供测试控制返回值和检查调用。
        AdminHealthSnapshotPort.AdminHealthSnapshot snapshot = adapter(endpoint, chat, embedding, mock(JdbcTemplate.class))
                // 读取快照，用于当前调用的参数或返回值。
                .snapshot();

        // 开始校验实际结果 snapshot.status()).isEqualTo("DOWN")，后续链式断言给出期望。
        assertThat(snapshot.status()).isEqualTo("DOWN");
        // 开始校验实际结果 snapshot.components()).containsEntry("db", "UP").containsEntry("redis", "DOWN")，后续链式断言给出期望。
        assertThat(snapshot.components()).containsEntry("db", "UP").containsEntry("redis", "DOWN");
        // 开始校验实际结果 snapshot.models()).containsEntry("chat",，后续链式断言给出期望。
        assertThat(snapshot.models()).containsEntry("chat",
                // 通过 `new AdminHealthSnapshotPort.ModelSnapshot("CONFIGURED", "chat-model", null))` 完成当前依赖调用或数据转换。
                new AdminHealthSnapshotPort.ModelSnapshot("CONFIGURED", "chat-model", null));
        // 开始校验实际结果 snapshot.models()).containsEntry("embedding",，后续链式断言给出期望。
        assertThat(snapshot.models()).containsEntry("embedding",
                // 通过 `new AdminHealthSnapshotPort.ModelSnapshot("CONFIGURED", "embedding-model", 768))` 完成当前依赖调用或数据转换。
                new AdminHealthSnapshotPort.ModelSnapshot("CONFIGURED", "embedding-model", 768));
        // 开始校验实际结果 snapshot.toString()).doesNotContain("chat-secret", "embedding-secret", "https://")，后续链式断言给出期望。
        assertThat(snapshot.toString()).doesNotContain("chat-secret", "embedding-secret", "https://");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证任务队列汇总及失败任务错误的脱敏输出。
    void mapsTaskQueuesAndSanitizesFailedTaskErrors() throws Exception {
        // 创建数据库查询模板的模拟依赖，供测试控制返回值和检查调用。
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        // 创建failedTaskSql（AtomicReference<String>），初始化参数见当前表达式。
        AtomicReference<String> failedTaskSql = new AtomicReference<>();
        // 执行参数化数据库读取，将结果交给当前行映射或目标类型处理。
        when(jdbc.query(anyString(), any(RowMapper.class))).thenAnswer(invocation -> {
            // 计算SQL文本（String）：`invocation.getArgument(0)`。
            String sql = invocation.getArgument(0);
            // 抑制声明范围内指定类型的编译警告。
            @SuppressWarnings("unchecked")
            // 通过 `RowMapper<Object> mapper = invocation.getArgument(1)` 完成当前依赖调用或数据转换。
            RowMapper<Object> mapper = invocation.getArgument(1);
            // 创建查询行的模拟依赖，供测试控制返回值和检查调用。
            ResultSet row = mock(ResultSet.class);
            // 根据 `sql.contains("queue_name")` 决定是否执行此分支。
            if (sql.contains("queue_name")) {
                // 配置依赖桩返回指定结果：when(row.getString("queue_name")).thenReturn("index-jobs")。
                when(row.getString("queue_name")).thenReturn("index-jobs");
                // 配置依赖桩返回指定结果：when(row.getLong("pending_count")).thenReturn(3L)。
                when(row.getLong("pending_count")).thenReturn(3L);
                // 配置依赖桩返回指定结果：when(row.getLong("failed_count")).thenReturn(2L)。
                when(row.getLong("failed_count")).thenReturn(2L);
            // 前一条件未满足时进入此分支，按下方逻辑处理剩余情况。
            } else {
                // 配置依赖桩返回指定结果：when(row.getString("task_id")).thenReturn("18446744073709551615")。
                when(row.getString("task_id")).thenReturn("18446744073709551615");
                // 配置依赖桩返回指定结果：when(row.getString("task_type")).thenReturn("KNOWLEDGE_INDEX")。
                when(row.getString("task_type")).thenReturn("KNOWLEDGE_INDEX");
                // 配置依赖桩返回指定结果：when(row.getString("target")).thenReturn("42")。
                when(row.getString("target")).thenReturn("42");
                // 配置依赖桩返回指定结果：when(row.getString("error_code")).thenReturn("MODEL_QUOTA_EXHAUSTED api-key=do-not-leak")。
                when(row.getString("error_code")).thenReturn("MODEL_QUOTA_EXHAUSTED api-key=do-not-leak");
                // 配置依赖桩返回指定结果：when(row.getInt("retry_count")).thenReturn(4)。
                when(row.getInt("retry_count")).thenReturn(4);
                // 配置依赖桩返回指定结果：when(row.getTimestamp("finished_at")).thenReturn(Timestamp.valueOf(LocalDateTime.parse("2026-10-20T…。
                when(row.getTimestamp("finished_at")).thenReturn(Timestamp.valueOf(LocalDateTime.parse("2026-10-20T10:00:00")));
                // 通过 `failedTaskSql.set(sql)` 完成当前依赖调用或数据转换。
                failedTaskSql.set(sql);
            }
            // 返回 `List.of(mapper.mapRow(row, 0))`，作为当前方法的处理结果。
            return List.of(mapper.mapRow(row, 0));
        });

        // 创建tasks的模拟依赖，供测试控制返回值和检查调用。
        AdminHealthSnapshotPort.AdminTaskSnapshot tasks = adapter(
                // 通过 `mock(HealthEndpoint.class), new ChatProperties(), new EmbeddingProperties(), jdbc).taskSnapshot()` 完成当前依赖调用或数据转换。
                mock(HealthEndpoint.class), new ChatProperties(), new EmbeddingProperties(), jdbc).taskSnapshot();

        // 开始校验实际结果 tasks.queues()).containsExactly(new AdminHealthSnapshotPort.QueueSnapshot("index-jobs", 3, 2))，后续链式断言给出期望。
        assertThat(tasks.queues()).containsExactly(new AdminHealthSnapshotPort.QueueSnapshot("index-jobs", 3, 2));
        // 开始校验实际结果 tasks.failedTasks()).containsExactly(new AdminHealthSnapshotPort.FailedTaskSnapshot(，后续链式断言给出期望。
        assertThat(tasks.failedTasks()).containsExactly(new AdminHealthSnapshotPort.FailedTaskSnapshot(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "18446744073709551615", "KNOWLEDGE_INDEX", "42", "任务执行失败，请联系管理员。", 4,
                // 通过 `LocalDateTime.parse("2026-10-20T10:00:00")))` 完成当前依赖调用或数据转换。
                LocalDateTime.parse("2026-10-20T10:00:00")));
        // 开始校验实际结果 failedTaskSql.get()).contains("FROM ops_outbox_event", "status = 'DEAD'", "processed_at")，后续链式断言给出期望。
        assertThat(failedTaskSql.get()).contains("FROM ops_outbox_event", "status = 'DEAD'", "processed_at");
        // 开始校验实际结果 tasks.toString()).doesNotContain("do-not-leak", "api-key")，后续链式断言给出期望。
        assertThat(tasks.toString()).doesNotContain("do-not-leak", "api-key");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证 DEAD 状态 outbox 事件被纳入失败任务详情。
    void mapsDeadOutboxEventsIntoFailedTaskDetails() throws Exception {
        // 创建数据库查询模板的模拟依赖，供测试控制返回值和检查调用。
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        // 执行参数化数据库读取，将结果交给当前行映射或目标类型处理。
        when(jdbc.query(anyString(), any(RowMapper.class))).thenAnswer(invocation -> {
            // 计算SQL文本（String）：`invocation.getArgument(0)`。
            String sql = invocation.getArgument(0);
            // 抑制声明范围内指定类型的编译警告。
            @SuppressWarnings("unchecked")
            // 通过 `RowMapper<Object> mapper = invocation.getArgument(1)` 完成当前依赖调用或数据转换。
            RowMapper<Object> mapper = invocation.getArgument(1);
            // 创建查询行的模拟依赖，供测试控制返回值和检查调用。
            ResultSet row = mock(ResultSet.class);
            // 根据 `sql.contains("queue_name")` 决定是否执行此分支。
            if (sql.contains("queue_name")) {
                // 配置依赖桩返回指定结果：when(row.getString("queue_name")).thenReturn("outbox-events")。
                when(row.getString("queue_name")).thenReturn("outbox-events");
                // 配置依赖桩返回指定结果：when(row.getLong("pending_count")).thenReturn(0L)。
                when(row.getLong("pending_count")).thenReturn(0L);
                // 配置依赖桩返回指定结果：when(row.getLong("failed_count")).thenReturn(1L)。
                when(row.getLong("failed_count")).thenReturn(1L);
            // 前一条件未满足时进入此分支，按下方逻辑处理剩余情况。
            } else {
                // 配置依赖桩返回指定结果：when(row.getString("task_id")).thenReturn("88070001")。
                when(row.getString("task_id")).thenReturn("88070001");
                // 配置依赖桩返回指定结果：when(row.getString("task_type")).thenReturn("OUTBOX_PRODUCT_UPSERT")。
                when(row.getString("task_type")).thenReturn("OUTBOX_PRODUCT_UPSERT");
                // 配置依赖桩返回指定结果：when(row.getString("target")).thenReturn("PRODUCT:77")。
                when(row.getString("target")).thenReturn("PRODUCT:77");
                // 配置依赖桩返回指定结果：when(row.getString("error_code")).thenReturn("INDEX_UNAVAILABLE")。
                when(row.getString("error_code")).thenReturn("INDEX_UNAVAILABLE");
                // 配置依赖桩返回指定结果：when(row.getInt("retry_count")).thenReturn(3)。
                when(row.getInt("retry_count")).thenReturn(3);
                // 为依赖调用设置当前测试需要的行为。
                when(row.getTimestamp("finished_at"))
                        // 配置依赖桩返回指定结果：.thenReturn(Timestamp.valueOf(LocalDateTime.parse("2026-10-20T11:00:00")))。
                        .thenReturn(Timestamp.valueOf(LocalDateTime.parse("2026-10-20T11:00:00")));
            }
            // 返回 `List.of(mapper.mapRow(row, 0))`，作为当前方法的处理结果。
            return List.of(mapper.mapRow(row, 0));
        });

        // 创建tasks的模拟依赖，供测试控制返回值和检查调用。
        AdminHealthSnapshotPort.AdminTaskSnapshot tasks = adapter(
                // 通过 `mock(HealthEndpoint.class), new ChatProperties(), new EmbeddingProperties(), jdbc).taskSnapshot()` 完成当前依赖调用或数据转换。
                mock(HealthEndpoint.class), new ChatProperties(), new EmbeddingProperties(), jdbc).taskSnapshot();

        // 开始校验实际结果 tasks.queues()).containsExactly(new AdminHealthSnapshotPort.QueueSnapshot("outbox-events", 0, 1))，后续链式断言给出期望。
        assertThat(tasks.queues()).containsExactly(new AdminHealthSnapshotPort.QueueSnapshot("outbox-events", 0, 1));
        // 开始校验实际结果 tasks.failedTasks()).containsExactly(new AdminHealthSnapshotPort.FailedTaskSnapshot(，后续链式断言给出期望。
        assertThat(tasks.failedTasks()).containsExactly(new AdminHealthSnapshotPort.FailedTaskSnapshot(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "88070001", "OUTBOX_PRODUCT_UPSERT", "PRODUCT:77", "搜索索引服务暂不可用。", 3,
                // 通过 `LocalDateTime.parse("2026-10-20T11:00:00")))` 完成当前依赖调用或数据转换。
                LocalDateTime.parse("2026-10-20T11:00:00")));
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证缺少组件状态时返回 UNKNOWN。
    void mapsNullActuatorComponentStatusToUnknown() {
        // 创建endpoint的模拟依赖，供测试控制返回值和检查调用。
        HealthEndpoint endpoint = mock(HealthEndpoint.class);
        // 配置依赖桩返回指定结果：when(endpoint.health()).thenReturn(null)。
        when(endpoint.health()).thenReturn(null);

        // 创建快照的模拟依赖，供测试控制返回值和检查调用。
        AdminHealthSnapshotPort.AdminHealthSnapshot snapshot = adapter(
                // 通过 `endpoint, new ChatProperties(), new EmbeddingProperties(), mock(JdbcTemplate.class)).snapshot()` 完成当前依赖调用或数据转换。
                endpoint, new ChatProperties(), new EmbeddingProperties(), mock(JdbcTemplate.class)).snapshot();

        // 开始校验实际结果 snapshot.status()).isEqualTo("UNKNOWN")，后续链式断言给出期望。
        assertThat(snapshot.status()).isEqualTo("UNKNOWN");
        // 开始校验实际结果 snapshot.components()).containsEntry("application", "UNKNOWN")，后续链式断言给出期望。
        assertThat(snapshot.components()).containsEntry("application", "UNKNOWN");
        // 开始校验实际结果 snapshot.models().get("chat").status()).isEqualTo("NOT_CONFIGURED")，后续链式断言给出期望。
        assertThat(snapshot.models().get("chat").status()).isEqualTo("NOT_CONFIGURED");
        // 开始校验实际结果 snapshot.models().get("embedding").status()).isEqualTo("NOT_CONFIGURED")，后续链式断言给出期望。
        assertThat(snapshot.models().get("embedding").status()).isEqualTo("NOT_CONFIGURED");
    }

    // 用测试替身组装健康快照适配器。
    private static ActuatorAdminHealthSnapshotAdapter adapter(
            // 接收endpoint参数（HealthEndpoint），供当前方法处理。
            HealthEndpoint endpoint, ChatProperties chat, EmbeddingProperties embedding, JdbcTemplate jdbc) {
        // 创建并返回 ActuatorAdminHealthSnapshotAdapter 结果，字段值由当前表达式给出。
        return new ActuatorAdminHealthSnapshotAdapter(endpoint, chat, embedding, jdbc);
    }
}
