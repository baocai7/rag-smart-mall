package com.example.smartmall.auth.infrastructure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smart-mall.security.login")
public record LoginSecurityProperties(
        int maxFailures,
        Duration failureWindow,
        Duration lockDuration,
        int ipMaxAttempts,
        int accountMaxAttempts,
        Duration rateWindow) {
}
