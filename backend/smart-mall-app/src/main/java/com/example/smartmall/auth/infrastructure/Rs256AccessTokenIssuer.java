package com.example.smartmall.auth.infrastructure;

import com.example.smartmall.auth.domain.AccessToken;
import com.example.smartmall.auth.domain.AccessTokenIssuer;
import com.example.smartmall.auth.application.AuthTokenProperties;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

@Component
public class Rs256AccessTokenIssuer implements AccessTokenIssuer {

    private final JwtEncoder encoder;
    private final AuthTokenProperties properties;
    private final TraceIdGenerator tokenIdGenerator;
    private final Clock clock;

    public Rs256AccessTokenIssuer(
            JwtEncoder encoder,
            AuthTokenProperties properties,
            TraceIdGenerator tokenIdGenerator,
            Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.tokenIdGenerator = tokenIdGenerator;
        this.clock = clock;
    }

    @Override
    public AccessToken issue(long userId, String username, List<String> roles) {
        Instant issuedAt = clock.instant();
        Instant expiresAt = issuedAt.plus(properties.accessTtl());
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256)
                .keyId(properties.keyId())
                .build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .audience(List.of(properties.audience()))
                .subject(Long.toUnsignedString(userId))
                .id(tokenIdGenerator.next())
                .issuedAt(issuedAt)
                .notBefore(issuedAt)
                .expiresAt(expiresAt)
                .claim("username", username)
                .claim("roles", List.copyOf(roles))
                .build();
        String value = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new AccessToken(value, expiresAt);
    }
}
