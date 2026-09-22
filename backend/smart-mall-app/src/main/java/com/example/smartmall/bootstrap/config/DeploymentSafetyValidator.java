package com.example.smartmall.bootstrap.config;

import com.example.smartmall.bootstrap.security.CorsProperties;
import com.example.smartmall.bootstrap.security.SecuritySecretsProperties;
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

public final class DeploymentSafetyValidator {

    private static final String DEV_DATABASE = "smart_mall";
    private static final String DEV_BUCKET = "smart-mall-dev";

    private DeploymentSafetyValidator() {
    }

    public static void validate(
            String activeProfile,
            DeploymentResourceProperties resources,
            SecuritySecretsProperties secrets,
            CorsProperties cors,
            MinioProperties minio) {
        List<String> violations = new ArrayList<>();

        requireEqual(resources.environmentName(), activeProfile,
                "smart-mall.deployment.environment-name", violations);
        requireNonDev(resources.databaseName(), DEV_DATABASE,
                "smart-mall.deployment.database-name", violations);
        requireNonDev(resources.minioBucket(), DEV_BUCKET,
                "smart-mall.deployment.minio-bucket", violations);
        requireText(resources.elasticsearchIndexPrefix(),
                "smart-mall.deployment.elasticsearch-index-prefix", violations);
        requireText(secrets.jwtPrivateKey(), "JWT_PRIVATE_KEY", violations);
        requireText(secrets.jwtPublicKey(), "JWT_PUBLIC_KEY", violations);
        requireText(secrets.piiEncryptionKey(), "PII_ENCRYPTION_KEY", violations);
        requireText(secrets.piiHmacKey(), "PII_HMAC_KEY", violations);

        if (!minio.enabled() || !minio.isConfigurationComplete()) {
            violations.add("MinIO must be enabled and fully configured");
        }
        if (!resources.minioBucket().equals(minio.bucket())) {
            violations.add("deployment MinIO bucket must match the configured MinIO bucket");
        }
        if (cors.allowedOrigins().isEmpty()) {
            violations.add("CORS_ALLOWED_ORIGINS must contain at least one HTTPS origin");
        } else {
            cors.allowedOrigins().forEach(origin -> requireHttpsOrigin(origin, violations));
        }

        if (!violations.isEmpty()) {
            throw new IllegalStateException(
                    "Unsafe " + activeProfile + " configuration: " + String.join("; ", violations));
        }
    }

    private static void requireEqual(
            String actual,
            String expected,
            String property,
            List<String> violations) {
        if (!expected.equals(actual)) {
            violations.add(property + " must equal " + expected);
        }
    }

    private static void requireNonDev(
            String value,
            String devValue,
            String property,
            List<String> violations) {
        if (!hasText(value) || devValue.equalsIgnoreCase(value.trim())) {
            violations.add(property + " must be explicitly isolated from dev");
        }
    }

    private static void requireText(String value, String property, List<String> violations) {
        if (!hasText(value)) {
            violations.add(property + " is required");
        }
    }

    private static void requireHttpsOrigin(String origin, List<String> violations) {
        try {
            URI uri = URI.create(origin);
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || uri.getHost() == null
                    || uri.getUserInfo() != null
                    || uri.getPath() != null && !uri.getPath().isEmpty()
                    || uri.getQuery() != null
                    || uri.getFragment() != null) {
                violations.add("CORS origin must be an HTTPS origin without path/query/fragment: " + origin);
            }
        } catch (IllegalArgumentException exception) {
            violations.add("CORS origin is invalid: " + origin);
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
