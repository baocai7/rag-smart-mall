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
    private static final String LOGIN_MAPPER_LEVEL =
            "logging.level.com.example.smartmall.auth.infrastructure.UserLoginMapper";
    private static final String SESSION_MAPPER_LEVEL =
            "logging.level.com.example.smartmall.auth.infrastructure.AuthSessionMapper";
    private static final String RBAC_MAPPER_LEVEL =
            "logging.level.com.example.smartmall.auth.infrastructure.RbacMapper";

    @Test
    void authenticationSqlParametersAreNotLoggedAtDebugLevel() throws IOException {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader()
                .load("application-dev", new ClassPathResource("application-dev.yml"));

        assertThat(property(sources, REGISTRATION_MAPPER_LEVEL)).isEqualTo("INFO");
        assertThat(property(sources, LOGIN_MAPPER_LEVEL)).isEqualTo("INFO");
        assertThat(property(sources, SESSION_MAPPER_LEVEL)).isEqualTo("INFO");
        assertThat(property(sources, RBAC_MAPPER_LEVEL)).isEqualTo("INFO");
    }

    private Object property(List<PropertySource<?>> sources, String name) {
        return sources.stream()
                .map(source -> source.getProperty(name))
                .filter(value -> value != null)
                .findFirst()
                .orElse(null);
    }
}
