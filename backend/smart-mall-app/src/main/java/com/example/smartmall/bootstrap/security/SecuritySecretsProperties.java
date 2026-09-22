package com.example.smartmall.bootstrap.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smart-mall.security.secrets")
public record SecuritySecretsProperties(
        String jwtPrivateKey,
        String jwtPublicKey,
        String piiEncryptionKey,
        String piiHmacKey) {
}
