package com.example.smartmall.auth.domain;

import java.time.LocalDateTime;
import java.util.Optional;

public interface AuthSessionRepository {

    void create(RefreshSession session);

    Optional<RefreshSession> findByRefreshTokenHashForUpdate(byte[] refreshTokenHash);

    boolean markRotated(long sessionId, LocalDateTime rotatedAt);

    void revokeFamily(String tokenFamilyId, LocalDateTime revokedAt);

    Optional<SessionAccount> findActiveAccount(long userId);
}
