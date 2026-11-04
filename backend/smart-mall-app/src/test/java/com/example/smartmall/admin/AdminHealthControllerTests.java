package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.smartmall.admin.api.AdminHealthController;
import com.example.smartmall.admin.api.AdminHealthResponse;
import com.example.smartmall.admin.application.AdminHealthService;
import com.example.smartmall.admin.application.AdminHealthSnapshotPort;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

class AdminHealthControllerTests {

    @Test
    void returnsOnlyStatusAndNonSensitiveModelConfiguration() {
        var body = controller(port(
                new AdminHealthSnapshotPort.AdminHealthSnapshot(
                        "UP", Map.of("application", "UP"), Map.of(
                        "chat", new AdminHealthSnapshotPort.ModelSnapshot("CONFIGURED", "chat-model", null),
                        "embedding", new AdminHealthSnapshotPort.ModelSnapshot("CONFIGURED", "text-embedding-v4", 1024))),
                new AdminHealthSnapshotPort.AdminTaskSnapshot(List.of(), List.of())))
                .health().getBody().data();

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
        var body = controller(port(
                new AdminHealthSnapshotPort.AdminHealthSnapshot(
                        "DOWN", Map.of("application", "DOWN"), Map.of(
                        "chat", new AdminHealthSnapshotPort.ModelSnapshot("NOT_CONFIGURED", null, null),
                        "embedding", new AdminHealthSnapshotPort.ModelSnapshot("NOT_CONFIGURED", "text-embedding-v4", null))),
                new AdminHealthSnapshotPort.AdminTaskSnapshot(List.of(), List.of())))
                .health().getBody().data();

        assertThat(body.status()).isEqualTo("DOWN");
        assertThat(body.models().get("chat").status()).isEqualTo("NOT_CONFIGURED");
        assertThat(body.models().get("embedding").status()).isEqualTo("NOT_CONFIGURED");
    }

    @Test
    void mapsQueueAndFailedTaskSnapshots() {
        LocalDateTime failedAt = LocalDateTime.parse("2026-10-20T12:34:56");
        var body = controller(port(
                new AdminHealthSnapshotPort.AdminHealthSnapshot("UP", Map.of("mysql", "UP"), Map.of()),
                new AdminHealthSnapshotPort.AdminTaskSnapshot(
                        List.of(new AdminHealthSnapshotPort.QueueSnapshot("index-jobs", 4, 2),
                                new AdminHealthSnapshotPort.QueueSnapshot("outbox-events", 7, 1)),
                        List.of(new AdminHealthSnapshotPort.FailedTaskSnapshot(
                                "18446744073709551615", "KNOWLEDGE_INDEX", "42", "任务执行超时。", 3, failedAt)))))
                .health().getBody().data();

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
        when(port.mayRead(7)).thenReturn(true);
        when(port.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot(
                "UP", Map.of("application", "UP"), Map.of()));
        when(port.taskSnapshot()).thenReturn(null);

        var body = controller(port).health().getBody().data();

        assertThat(body.queues()).isEmpty();
        assertThat(body.failedTasks()).isEmpty();
    }

    @Test
    void requiresHealthReadAuthority() throws NoSuchMethodException {
        Method health = AdminHealthController.class.getDeclaredMethod("health");

        assertThat(health.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAuthority('health:read')");
    }

    private static AdminHealthSnapshotPort port(AdminHealthSnapshotPort.AdminHealthSnapshot snapshot,
            AdminHealthSnapshotPort.AdminTaskSnapshot tasks) {
        AdminHealthSnapshotPort port = mock(AdminHealthSnapshotPort.class);
        when(port.mayRead(7)).thenReturn(true);
        when(port.snapshot()).thenReturn(snapshot);
        when(port.taskSnapshot()).thenReturn(tasks);
        return port;
    }

    private static AdminHealthController controller(AdminHealthSnapshotPort port) {
        CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of("health:read"))));
        return new AdminHealthController(new AdminHealthService(port, principals));
    }
}
