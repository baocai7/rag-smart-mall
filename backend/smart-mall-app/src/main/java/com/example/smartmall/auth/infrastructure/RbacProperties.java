package com.example.smartmall.auth.infrastructure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smart-mall.security.rbac")
public record RbacProperties(Duration cacheTtl) {

    public RbacProperties {
        if (cacheTtl == null || cacheTtl.isZero() || cacheTtl.isNegative()) {
            throw new IllegalArgumentException("RBAC cache TTL must be positive");
        }
    }
}
