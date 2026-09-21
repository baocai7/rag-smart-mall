package com.example.smartmall.auth.application;

import com.example.smartmall.auth.domain.AccountNormalizer;
import com.example.smartmall.auth.domain.LoginAccount;
import com.example.smartmall.auth.domain.LoginPolicy;
import com.example.smartmall.auth.domain.LoginRateLimiter;
import com.example.smartmall.auth.domain.SensitiveValueHasher;
import com.example.smartmall.auth.domain.UserLoginRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserLoginService {

    private static final String ACTIVE = "ACTIVE";
    private static final String LOCKED = "LOCKED";
    private final UserLoginRepository repository;
    private final SensitiveValueHasher sensitiveValueHasher;
    private final LoginRateLimiter rateLimiter;
    private final LoginPolicy policy;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final String dummyPasswordHash;

    public UserLoginService(
            UserLoginRepository repository,
            SensitiveValueHasher sensitiveValueHasher,
            LoginRateLimiter rateLimiter,
            LoginPolicy policy,
            PasswordEncoder passwordEncoder,
            Clock clock) {
        this.repository = repository;
        this.sensitiveValueHasher = sensitiveValueHasher;
        this.rateLimiter = rateLimiter;
        this.policy = policy;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.dummyPasswordHash = passwordEncoder.encode("dummy-password-never-used");
    }

    @Transactional(noRollbackFor = InvalidCredentialsException.class)
    public AuthenticatedUser login(LoginUserCommand command) {
        String account = AccountNormalizer.loginAccount(command.account());
        rateLimiter.checkAllowed(command.clientAddress(), account);

        Optional<LoginAccount> accountResult = AccountNormalizer.isPhone(account)
                ? repository.findByMobileHashForUpdate(sensitiveValueHasher.hash(account))
                : repository.findByUsernameForUpdate(account);

        if (accountResult.isEmpty()) {
            passwordEncoder.matches(command.password(), dummyPasswordHash);
            throw invalidCredentials();
        }

        LoginAccount loginAccount = accountResult.orElseThrow();
        boolean passwordMatches = passwordEncoder.matches(command.password(), loginAccount.passwordHash());
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);

        if (!ACTIVE.equals(loginAccount.status()) && !LOCKED.equals(loginAccount.status())) {
            throw invalidCredentials();
        }
        if (LOCKED.equals(loginAccount.status())
                && loginAccount.lockedUntil() != null
                && loginAccount.lockedUntil().isAfter(now)) {
            throw invalidCredentials();
        }

        if (!passwordMatches) {
            recordFailure(loginAccount, now);
            throw invalidCredentials();
        }

        repository.recordSuccess(loginAccount.id(), now);
        return new AuthenticatedUser(
                loginAccount.id(),
                loginAccount.username(),
                repository.findActiveRoleCodes(loginAccount.id()));
    }

    private void recordFailure(LoginAccount account, LocalDateTime now) {
        LocalDateTime windowStartedAt = account.failedLoginWindowStartedAt();
        boolean newWindow = windowStartedAt == null
                || !windowStartedAt.plus(policy.failureWindow()).isAfter(now);
        int failedCount = newWindow ? 1 : account.failedLoginCount() + 1;
        LocalDateTime effectiveWindowStart = newWindow ? now : windowStartedAt;
        boolean shouldLock = failedCount >= policy.maxFailures();

        repository.recordFailure(
                account.id(),
                Math.min(failedCount, policy.maxFailures()),
                effectiveWindowStart,
                shouldLock ? LOCKED : ACTIVE,
                shouldLock ? now.plus(policy.lockDuration()) : null);
    }

    private InvalidCredentialsException invalidCredentials() {
        return new InvalidCredentialsException();
    }
}
