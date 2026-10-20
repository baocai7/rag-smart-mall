package com.example.smartmall.bootstrap.health;

import com.example.smartmall.admin.application.AdminHealthSnapshotPort;
import com.example.smartmall.embedding.infrastructure.EmbeddingProperties;
import com.example.smartmall.rag.infrastructure.ChatProperties;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.actuate.health.CompositeHealth;
import org.springframework.boot.actuate.health.HealthComponent;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.stereotype.Component;

@Component
public class ActuatorAdminHealthSnapshotAdapter implements AdminHealthSnapshotPort {

    private final HealthEndpoint healthEndpoint;
    private final ChatProperties chatProperties;
    private final EmbeddingProperties embeddingProperties;

    public ActuatorAdminHealthSnapshotAdapter(
            HealthEndpoint healthEndpoint,
            ChatProperties chatProperties,
            EmbeddingProperties embeddingProperties) {
        this.healthEndpoint = healthEndpoint;
        this.chatProperties = chatProperties;
        this.embeddingProperties = embeddingProperties;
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

    private static String statusOf(HealthComponent component) {
        return component == null || component.getStatus() == null
                ? "UNKNOWN" : component.getStatus().getCode();
    }

    private static String configuredStatus(boolean configured) {
        return configured ? "CONFIGURED" : "NOT_CONFIGURED";
    }
}
