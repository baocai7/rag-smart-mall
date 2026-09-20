package com.example.smartmall.bootstrap.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smart-mall.deployment")
public record DeploymentResourceProperties(
        String environmentName,
        String databaseName,
        String minioBucket,
        String elasticsearchIndexPrefix) {
}
