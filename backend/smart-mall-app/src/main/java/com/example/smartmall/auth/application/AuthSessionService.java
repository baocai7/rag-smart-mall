package com.example.smartmall.auth.application;

import com.example.smartmall.auth.domain.AccessToken;
import com.example.smartmall.auth.domain.AccessTokenIssuer;
import com.example.smartmall.auth.domain.AuthSessionRepository;
import com.example.smartmall.auth.domain.RefreshSession;
import com.example.smartmall.auth.domain.SecureTokenGenerator;
import com.example.smartmall.auth.domain.SensitiveValueHasher;
import com.example.smartmall.auth.domain.SessionAccount;
import com.example.smartmall.auth.domain.SessionIdGenerator;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthSessionService {

    private static final String ACTIVE = "ACTIVE";

    private final AuthSessionRepository repository;
    private final SessionIdGenerator sessionIdGenerator;
    private final SecureTokenGenerator tokenGenerator;
    private final AccessTokenIssuer accessTokenIssuer;
    private final SensitiveValueHasher sensitiveValueHasher;
    private final AuthTokenProperties properties;
    private final TraceIdGenerator familyIdGenerator;
    private final Clock clock;

    public AuthSessionService(
            AuthSessionRepository repository,
            SessionIdGenerator sessionIdGenerator,
            SecureTokenGenerator tokenGenerator,
            AccessTokenIssuer accessTokenIssuer,
            SensitiveValueHasher sensitiveValueHasher,
            AuthTokenProperties properties,
            TraceIdGenerator familyIdGenerator,
            Clock clock) {
        this.repository = repository;
        this.sessionIdGenerator = sessionIdGenerator;
        this.tokenGenerator = tokenGenerator;
        this.accessTokenIssuer = accessTokenIssuer;
        this.sensitiveValueHasher = sensitiveValueHasher;
        this.properties = properties;
        this.familyIdGenerator = familyIdGenerator;
        this.clock = clock;
    }

    @Transactional
    public IssuedAuthSession issue(
            AuthenticatedUser user,
            String clientAddress,
            String userAgent) {
        Instant now = clock.instant();
        Instant refreshExpiresAt = now.plus(properties.refreshTtl());
        String refreshToken = tokenGenerator.nextToken();
        repository.create(new RefreshSession(
                sessionIdGenerator.nextId(),
                user.id(),
                familyIdGenerator.next(),
                tokenGenerator.hash(refreshToken),
                optionalHash("session-ip:", clientAddress),
                optionalHash("session-user-agent:", userAgent),
                ACTIVE,
                LocalDateTime.ofInstant(refreshExpiresAt, ZoneOffset.UTC),
                null,
                LocalDateTime.ofInstant(now, ZoneOffset.UTC)));
        return issued(user, refreshToken, refreshExpiresAt);
    }

    @Transactional(noRollbackFor = InvalidSessionException.class)
    public IssuedAuthSession refresh(
            String refreshToken,
            String clientAddress,
            String userAgent) {
        RefreshSession current = repository.findByRefreshTokenHashForUpdate(tokenGenerator.hash(refreshToken))
                .orElseThrow(InvalidSessionException::new);
        Instant now = clock.instant();
        LocalDateTime nowUtc = LocalDateTime.ofInstant(now, ZoneOffset.UTC);

        if (!ACTIVE.equals(current.status()) || !current.expiresAt().isAfter(nowUtc)) {
            repository.revokeFamily(current.tokenFamilyId(), nowUtc);
            throw new InvalidSessionException();
        }

        SessionAccount account = repository.findActiveAccount(current.userId())
                .orElseGet(() -> {
                    repository.revokeFamily(current.tokenFamilyId(), nowUtc);
                    throw new InvalidSessionException();
                });

        if (!repository.markRotated(current.id(), nowUtc)) {
            repository.revokeFamily(current.tokenFamilyId(), nowUtc);
            throw new InvalidSessionException();
        }

        String nextRefreshToken = tokenGenerator.nextToken();
        repository.create(new RefreshSession(
                sessionIdGenerator.nextId(),
                account.id(),
                current.tokenFamilyId(),
                tokenGenerator.hash(nextRefreshToken),
                optionalHash("session-ip:", clientAddress),
                optionalHash("session-user-agent:", userAgent),
                ACTIVE,
                current.expiresAt(),
                null,
                nowUtc));

        AuthenticatedUser user = new AuthenticatedUser(account.id(), account.username(), account.roles());
        return issued(
                user,
                nextRefreshToken,
                current.expiresAt().toInstant(ZoneOffset.UTC));
    }

    @Transactional
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        repository.findByRefreshTokenHashForUpdate(tokenGenerator.hash(refreshToken))
                .ifPresent(session -> repository.revokeFamily(
                        session.tokenFamilyId(),
                        LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)));
    }

    private IssuedAuthSession issued(
            AuthenticatedUser user,
            String refreshToken,
            Instant refreshExpiresAt) {
        AccessToken accessToken = accessTokenIssuer.issue(user.id(), user.username(), user.roles());
        return new IssuedAuthSession(
                user,
                accessToken.value(),
                Math.max(0, Duration.between(clock.instant(), accessToken.expiresAt()).toSeconds()),
                refreshToken,
                tokenGenerator.nextToken(),
                refreshExpiresAt);
    }

    private byte[] optionalHash(String purpose, String value) {
        return value == null || value.isBlank()
                ? null
                : sensitiveValueHasher.hash(purpose + value);
    }
}
