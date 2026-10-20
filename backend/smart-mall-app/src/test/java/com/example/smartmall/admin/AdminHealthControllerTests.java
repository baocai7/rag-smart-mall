package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.smartmall.admin.api.AdminHealthController;
import com.example.smartmall.admin.application.AdminHealthSnapshotPort;
import java.util.Map;
import org.junit.jupiter.api.Test;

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
}
