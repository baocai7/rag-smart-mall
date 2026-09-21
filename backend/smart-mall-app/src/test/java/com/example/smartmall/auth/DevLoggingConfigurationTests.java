package com.example.smartmall.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

class DevLoggingConfigurationTests {

    private static final String REGISTRATION_MAPPER_LEVEL =
            "logging.level.com.example.smartmall.auth.infrastructure.UserRegistrationMapper";

    @Test
    void registrationSqlParametersAreNotLoggedAtDebugLevel() throws IOException {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader()
                .load("application-dev", new ClassPathResource("application-dev.yml"));

        Object configuredLevel = sources.stream()
                .map(source -> source.getProperty(REGISTRATION_MAPPER_LEVEL))
                .filter(value -> value != null)
                .findFirst()
                .orElse(null);

        assertThat(configuredLevel).isEqualTo("INFO");
    }
}
