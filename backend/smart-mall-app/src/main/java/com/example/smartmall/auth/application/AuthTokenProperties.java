package com.example.smartmall.auth.application;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smart-mall.security.tokens")
public record AuthTokenProperties(
        String issuer,
        String audience,
        String keyId,
        Duration accessTtl,
        Duration refreshTtl,
        String refreshCookieName,
        String csrfCookieName,
        boolean secureCookies) {
}
