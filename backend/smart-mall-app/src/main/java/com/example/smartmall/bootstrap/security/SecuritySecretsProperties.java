package com.example.smartmall.bootstrap.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smart-mall.security.secrets")
public record SecuritySecretsProperties(
        String jwtSigningKey,
        String piiEncryptionKey,
        String piiHmacKey) {
}
