package com.example.smartmall.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class MinioPropertiesTests {

    @Test
    void existingConfigurationBindsWithFiniteDefaultsAndAllowsOverrides() {
        var defaults = bind(Map.of("smart-mall.infrastructure.minio.enabled", "false"));
        assertThat(defaults.connectTimeout()).isEqualTo(Duration.ofSeconds(2));
        assertThat(defaults.writeTimeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(defaults.readTimeout()).isEqualTo(Duration.ofSeconds(5));

        var custom = bind(Map.of(
                "smart-mall.infrastructure.minio.connect-timeout", "300ms",
                "smart-mall.infrastructure.minio.write-timeout", "2s",
                "smart-mall.infrastructure.minio.read-timeout", "1s"));
        assertThat(custom.connectTimeout()).isEqualTo(Duration.ofMillis(300));
        assertThat(custom.writeTimeout()).isEqualTo(Duration.ofSeconds(2));
        assertThat(custom.readTimeout()).isEqualTo(Duration.ofSeconds(1));
    }

    @Test
    void rejectsZeroNegativeAndSubMillisecondTimeouts() {
        for (String timeout : new String[] {"0s", "-1s", "1ns"}) {
            assertThatThrownBy(() -> bind(Map.of(
                    "smart-mall.infrastructure.minio.read-timeout", timeout)))
                    .hasRootCauseInstanceOf(IllegalArgumentException.class)
                    .hasStackTraceContaining("MinIO timeouts must be at least one millisecond.");
        }
    }

    private MinioProperties bind(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values))
                .bind("smart-mall.infrastructure.minio", Bindable.of(MinioProperties.class)).get();
    }
}
