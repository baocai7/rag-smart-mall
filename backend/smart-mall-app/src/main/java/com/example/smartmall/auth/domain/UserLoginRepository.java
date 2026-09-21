package com.example.smartmall.auth.domain;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface UserLoginRepository {

    Optional<LoginAccount> findByUsernameForUpdate(String normalizedUsername);

    Optional<LoginAccount> findByMobileHashForUpdate(byte[] mobileHash);

    void recordFailure(
            long userId,
            int failedCount,
            LocalDateTime windowStartedAt,
            String status,
            LocalDateTime lockedUntil);

    void recordSuccess(long userId, LocalDateTime loginAt);

    List<String> findActiveRoleCodes(long userId);
}
