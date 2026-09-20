package com.example.smartmall.bootstrap.config;

import com.example.smartmall.bootstrap.security.CorsProperties;
import com.example.smartmall.bootstrap.security.SecuritySecretsProperties;
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import java.util.Arrays;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
@Profile({"staging", "prod"})
public class DeploymentSafetyConfiguration {

    @Bean
    SmartInitializingSingleton deploymentSafetyValidator(
            Environment environment,
            DeploymentResourceProperties resources,
            SecuritySecretsProperties secrets,
            CorsProperties cors,
            MinioProperties minio) {
        return () -> DeploymentSafetyValidator.validate(
                activeDeploymentProfile(environment), resources, secrets, cors, minio);
    }

    private String activeDeploymentProfile(Environment environment) {
        return Arrays.stream(environment.getActiveProfiles())
                .filter(profile -> profile.equals("staging") || profile.equals("prod"))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("staging or prod profile is required"));
    }
}
