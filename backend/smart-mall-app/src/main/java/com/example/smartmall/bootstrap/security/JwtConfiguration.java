package com.example.smartmall.bootstrap.security;

import com.example.smartmall.auth.application.AuthTokenProperties;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.SecurityContext;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;

@Configuration(proxyBeanMethods = false)
public class JwtConfiguration {

    @Bean
    JwtEncoder jwtEncoder(SecuritySecretsProperties secrets, AuthTokenProperties properties) {
        RSAPublicKey publicKey = publicKey(secrets.jwtPublicKey());
        RSAPrivateKey privateKey = privateKey(secrets.jwtPrivateKey());
        validatePair(publicKey, privateKey);
        RSAKey rsaKey = new RSAKey.Builder(publicKey)
                .privateKey(privateKey)
                .keyID(properties.keyId())
                .build();
        return new NimbusJwtEncoder(new ImmutableJWKSet<SecurityContext>(new JWKSet(rsaKey)));
    }

    @Bean
    JwtDecoder jwtDecoder(SecuritySecretsProperties secrets, AuthTokenProperties properties) {
        RSAPublicKey publicKey = publicKey(secrets.jwtPublicKey());
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(publicKey)
                .signatureAlgorithm(SignatureAlgorithm.RS256)
                .build();

        OAuth2TokenValidator<Jwt> audience = new JwtClaimValidator<List<String>>(
                "aud", claim -> claim != null && claim.contains(properties.audience()));
        OAuth2TokenValidator<Jwt> keyId = token -> properties.keyId().equals(token.getHeaders().get("kid"))
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error(
                        "invalid_token", "JWT key id is invalid", null));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.issuer()), audience, keyId));
        return decoder;
    }

    private RSAPublicKey publicKey(String encoded) {
        try {
            byte[] key = Base64.getDecoder().decode(requireKey(encoded, "JWT_PUBLIC_KEY"));
            RSAPublicKey result = (RSAPublicKey) KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(key));
            validateSize(result.getModulus().bitLength());
            return result;
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalStateException("JWT_PUBLIC_KEY must be a Base64 X.509 RSA key", exception);
        }
    }

    private RSAPrivateKey privateKey(String encoded) {
        try {
            byte[] key = Base64.getDecoder().decode(requireKey(encoded, "JWT_PRIVATE_KEY"));
            RSAPrivateKey result = (RSAPrivateKey) KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(key));
            validateSize(result.getModulus().bitLength());
            return result;
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalStateException("JWT_PRIVATE_KEY must be a Base64 PKCS#8 RSA key", exception);
        }
    }

    private String requireKey(String encoded, String name) {
        if (encoded == null || encoded.isBlank()) {
            throw new IllegalStateException(name + " must be configured");
        }
        return encoded.trim();
    }

    private void validateSize(int bits) {
        if (bits < 2048) {
            throw new IllegalStateException("JWT RSA keys must be at least 2048 bits");
        }
    }

    private void validatePair(RSAPublicKey publicKey, RSAPrivateKey privateKey) {
        if (!publicKey.getModulus().equals(privateKey.getModulus())) {
            throw new IllegalStateException("JWT private and public keys do not match");
        }
    }
}
