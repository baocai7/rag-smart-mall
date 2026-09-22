package com.example.smartmall.bootstrap.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.bootstrap.security.CorsProperties;
import com.example.smartmall.bootstrap.security.SecuritySecretsProperties;
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import java.util.List;
import org.junit.jupiter.api.Test;

class DeploymentSafetyValidatorTests {

    @Test
    void acceptsIsolatedStagingConfiguration() {
        assertThatCode(() -> DeploymentSafetyValidator.validate(
                        "staging",
                        resources("staging", "smart_mall_staging", "smart-mall-staging"),
                        secrets("private", "public", "encryption", "hmac"),
                        new CorsProperties(List.of("https://staging.example.test")),
                        minio("smart-mall-staging")))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsMissingSecretsAndDevelopmentResources() {
        assertThatThrownBy(() -> DeploymentSafetyValidator.validate(
                        "prod",
                        resources("prod", "smart_mall", "smart-mall-dev"),
                        secrets("", "", "", ""),
                        new CorsProperties(List.of()),
                        minio("smart-mall-dev")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_PRIVATE_KEY")
                .hasMessageContaining("JWT_PUBLIC_KEY")
                .hasMessageContaining("explicitly isolated from dev")
                .hasMessageContaining("CORS_ALLOWED_ORIGINS");
    }

    @Test
    void rejectsInsecureOrPathBasedCorsOrigins() {
        assertThatThrownBy(() -> DeploymentSafetyValidator.validate(
                        "prod",
                        resources("prod", "smart_mall_prod", "smart-mall-prod"),
                        secrets("private", "public", "encryption", "hmac"),
                        new CorsProperties(List.of("http://example.test", "https://example.test/path")),
                        minio("smart-mall-prod")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("HTTPS origin");
    }

    private DeploymentResourceProperties resources(
            String environment,
            String database,
            String bucket) {
        return new DeploymentResourceProperties(environment, database, bucket, environment + "-index");
    }

    private SecuritySecretsProperties secrets(
            String privateKey,
            String publicKey,
            String encryption,
            String hmac) {
        return new SecuritySecretsProperties(privateKey, publicKey, encryption, hmac);
    }

    private MinioProperties minio(String bucket) {
        return new MinioProperties(true, "https://minio.example.test", "access", "secret", bucket);
    }
}
