package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.smartmall.admin.api.AdminHealthController;
import com.example.smartmall.admin.api.AdminHealthResponse;
import com.example.smartmall.admin.application.AdminHealthSnapshotPort;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

class AdminHealthControllerTests {

    @Test
    void returnsOnlyStatusAndNonSensitiveModelConfiguration() {
        AdminHealthSnapshotPort port = mock(AdminHealthSnapshotPort.class);
        when(port.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot(
                "UP", Map.of("application", "UP"), Map.of(
                        "chat", new AdminHealthSnapshotPort.ModelSnapshot("CONFIGURED", "chat-model", null),
                        "embedding", new AdminHealthSnapshotPort.ModelSnapshot("CONFIGURED", "text-embedding-v4", 1024))));

        var body = new AdminHealthController(port).health().getBody().data();

        assertThat(body.status()).isEqualTo("UP");
        assertThat(body.components()).containsEntry("application",
                new com.example.smartmall.admin.api.AdminHealthResponse.ComponentStatus("UP"));
        assertThat(body.models().get("chat").status()).isEqualTo("CONFIGURED");
        assertThat(body.models().get("chat").modelName()).isEqualTo("chat-model");
        assertThat(body.models().get("embedding").dimensions()).isEqualTo(1024);
        assertThat(body.toString()).doesNotContain("secret", "provider.invalid");
    }

    @Test
    void reportsUnconfiguredModelsWithoutFailingHealthRead() {
        AdminHealthSnapshotPort port = mock(AdminHealthSnapshotPort.class);
        when(port.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot(
                "DOWN", Map.of("application", "DOWN"), Map.of(
                        "chat", new AdminHealthSnapshotPort.ModelSnapshot("NOT_CONFIGURED", null, null),
                        "embedding", new AdminHealthSnapshotPort.ModelSnapshot("NOT_CONFIGURED", "text-embedding-v4", null))));

        var body = new AdminHealthController(port)
                .health().getBody().data();

        assertThat(body.status()).isEqualTo("DOWN");
        assertThat(body.models().get("chat").status()).isEqualTo("NOT_CONFIGURED");
        assertThat(body.models().get("embedding").status()).isEqualTo("NOT_CONFIGURED");
    }

    @Test
    void mapsQueueAndFailedTaskSnapshots() {
        AdminHealthSnapshotPort port = mock(AdminHealthSnapshotPort.class);
        LocalDateTime failedAt = LocalDateTime.parse("2026-10-20T12:34:56");
        when(port.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot(
                "UP", Map.of("mysql", "UP"), Map.of()));
        when(port.taskSnapshot()).thenReturn(new AdminHealthSnapshotPort.AdminTaskSnapshot(
                List.of(new AdminHealthSnapshotPort.QueueSnapshot("index-jobs", 4, 2),
                        new AdminHealthSnapshotPort.QueueSnapshot("outbox-events", 7, 1)),
                List.of(new AdminHealthSnapshotPort.FailedTaskSnapshot(
                        "18446744073709551615", "KNOWLEDGE_INDEX", "42", "任务执行超时。", 3, failedAt))));

        var body = new AdminHealthController(port).health().getBody().data();

        assertThat(body.queues()).containsExactly(
                new AdminHealthResponse.QueueStatus("index-jobs", 4, 2),
                new AdminHealthResponse.QueueStatus("outbox-events", 7, 1));
        assertThat(body.failedTasks()).containsExactly(new AdminHealthResponse.FailedTask(
                "18446744073709551615", "KNOWLEDGE_INDEX", "42", "任务执行超时。", 3, failedAt));
        assertThat(body.checkedAt().getOffset()).isEqualTo(java.time.ZoneOffset.UTC);
    }

    @Test
    void treatsMissingTaskSnapshotAsEmptyCollections() {
        AdminHealthSnapshotPort port = mock(AdminHealthSnapshotPort.class);
        when(port.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot(
                "UP", Map.of("application", "UP"), Map.of()));
        when(port.taskSnapshot()).thenReturn(null);

        var body = new AdminHealthController(port).health().getBody().data();

        assertThat(body.queues()).isEmpty();
        assertThat(body.failedTasks()).isEmpty();
    }

    @Test
    void requiresHealthReadAuthority() throws NoSuchMethodException {
        Method health = AdminHealthController.class.getDeclaredMethod("health");

        assertThat(health.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAuthority('health:read')");
    }
}
