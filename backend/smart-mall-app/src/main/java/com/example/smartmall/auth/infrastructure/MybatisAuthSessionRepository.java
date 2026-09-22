package com.example.smartmall.auth.infrastructure;

import com.example.smartmall.auth.domain.AuthSessionRepository;
import com.example.smartmall.auth.domain.RefreshSession;
import com.example.smartmall.auth.domain.SessionAccount;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class MybatisAuthSessionRepository implements AuthSessionRepository {

    private final AuthSessionMapper mapper;

    public MybatisAuthSessionRepository(AuthSessionMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public void create(RefreshSession session) {
        if (mapper.insert(session) != 1) {
            throw new IllegalStateException("Refresh session was not created");
        }
    }

    @Override
    public Optional<RefreshSession> findByRefreshTokenHashForUpdate(byte[] refreshTokenHash) {
        return Optional.ofNullable(mapper.findByRefreshTokenHashForUpdate(refreshTokenHash));
    }

    @Override
    public boolean markRotated(long sessionId, LocalDateTime rotatedAt) {
        return mapper.markRotated(sessionId, rotatedAt) == 1;
    }

    @Override
    public void revokeFamily(String tokenFamilyId, LocalDateTime revokedAt) {
        mapper.revokeFamily(tokenFamilyId, revokedAt);
    }

    @Override
    public Optional<SessionAccount> findActiveAccount(long userId) {
        AuthSessionMapper.SessionAccountRow row = mapper.findActiveAccount(userId);
        if (row == null) {
            return Optional.empty();
        }
        return Optional.of(new SessionAccount(
                row.id(), row.username(), mapper.findActiveRoleCodes(row.id())));
    }
}
