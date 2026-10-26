package com.example.smartmall.file.infrastructure.storage;

import io.minio.BucketExistsArgs;
import io.minio.MinioClient;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MinioProperties.class)
@ConditionalOnProperty(prefix = "smart-mall.infrastructure.minio", name = "enabled", havingValue = "true")
public class MinioConfiguration {

    @Bean
    MinioClient minioClient(MinioProperties properties) {
        MinioClient client = MinioClient.builder()
                .endpoint(properties.endpoint())
                .credentials(properties.accessKey(), properties.secretKey())
                .build();
        client.setTimeout(properties.connectTimeout().toMillis(), properties.writeTimeout().toMillis(),
                properties.readTimeout().toMillis());
        return client;
    }

    @Bean("minioHealthIndicator")
    HealthIndicator minioHealthIndicator(MinioClient client, MinioProperties properties) {
        return () -> {
            try {
                boolean exists = client.bucketExists(
                        BucketExistsArgs.builder().bucket(properties.bucket()).build());
                if (!exists) {
                    return Health.down()
                            .withDetail("bucket", properties.bucket())
                            .withDetail("reason", "bucket does not exist")
                            .build();
                }
                return Health.up().withDetail("bucket", properties.bucket()).build();
            } catch (Exception exception) {
                return Health.down(exception).withDetail("bucket", properties.bucket()).build();
            }
        };
    }
}
