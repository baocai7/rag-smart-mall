package com.example.smartmall.auth.infrastructure;

import com.example.smartmall.auth.domain.LoginAccount;
import com.example.smartmall.auth.domain.UserLoginRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class MybatisUserLoginRepository implements UserLoginRepository {

    private final UserLoginMapper mapper;

    public MybatisUserLoginRepository(UserLoginMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<LoginAccount> findByUsernameForUpdate(String normalizedUsername) {
        return Optional.ofNullable(mapper.findByUsernameForUpdate(normalizedUsername));
    }

    @Override
    public Optional<LoginAccount> findByMobileHashForUpdate(byte[] mobileHash) {
        return Optional.ofNullable(mapper.findByMobileHashForUpdate(mobileHash));
    }

    @Override
    public void recordFailure(
            long userId,
            int failedCount,
            LocalDateTime windowStartedAt,
            String status,
            LocalDateTime lockedUntil) {
        requireSingleRow(mapper.updateFailure(
                userId, failedCount, windowStartedAt, status, lockedUntil));
    }

    @Override
    public void recordSuccess(long userId, LocalDateTime loginAt) {
        requireSingleRow(mapper.updateSuccess(userId, loginAt));
    }

    @Override
    public List<String> findActiveRoleCodes(long userId) {
        return List.copyOf(mapper.findActiveRoleCodes(userId));
    }

    private void requireSingleRow(int affectedRows) {
        if (affectedRows != 1) {
            throw new IllegalStateException("Expected one user login row to be updated");
        }
    }
}
