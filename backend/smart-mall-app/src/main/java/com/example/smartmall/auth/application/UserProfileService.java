package com.example.smartmall.auth.application;

import com.example.smartmall.auth.domain.MobileProtector;
import com.example.smartmall.auth.domain.UserProfileRepository;
import com.example.smartmall.auth.domain.UserProfileRepository.StoredUserProfile;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserProfileService {

    private static final String NOT_FOUND_MESSAGE = "User profile was not found.";
    private static final String CONFLICT_MESSAGE = "User profile was changed by another request.";

    private final UserProfileRepository repository;
    private final MobileProtector mobileProtector;
    private final CurrentPrincipalProvider principals;

    public UserProfileService(
            UserProfileRepository repository,
            MobileProtector mobileProtector,
            CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.mobileProtector = mobileProtector;
        this.principals = principals;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    public UserProfileView get() {
        try {
            long actor = authorize();
            StoredUserProfile profile = repository.findActiveById(actor).orElse(null);
            if (profile == null) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            recheck(actor);
            return toView(profile);
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public UserProfileView update(UpdateUserProfileCommand command) {
        String nickname = normalizeNickname(command.nickname());
        try {
            long actor = authorize();
            if (actor != command.userId()) {
                throw denied();
            }
            StoredUserProfile current = repository.findActiveById(actor).orElse(null);
            if (current == null) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            if (current.version() != command.expectedVersion()) {
                recheck(actor);
                throw conflict();
            }
            if (!repository.updateNickname(actor, nickname, command.expectedVersion())) {
                recheck(actor);
                throw conflict();
            }
            recheck(actor);
            StoredUserProfile updated = repository.findActiveById(actor).orElse(null);
            if (updated == null) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            return toView(updated);
        } catch (DataAccessException | TransactionException exception) {
            throw writeUnavailable();
        }
    }

    private UserProfileView toView(StoredUserProfile profile) {
        String mobile = profile.mobileCipher() == null
                ? null
                : mobileProtector.reveal(profile.mobileCipher());
        return new UserProfileView(
                profile.id(),
                profile.username(),
                profile.nickname(),
                maskMobile(mobile),
                profile.status(),
                profile.version());
    }

    private long authorize() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        try {
            if (!repository.canAccessOwnProfile(actor)) {
                throw denied();
            }
            return actor;
        } catch (DataAccessException exception) {
            throw unavailable();
        }
    }

    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current customer profile permission is required.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Profile is currently unavailable.");
    }

    private ApiException writeUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Profile write is currently unavailable.");
    }

    private String normalizeNickname(String value) {
        String nickname = value == null ? "" : value.trim();
        if (nickname.isEmpty() || nickname.length() > 64) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Nickname must contain 1 to 64 characters.");
        }
        return nickname;
    }

    private String maskMobile(String mobile) {
        if (mobile == null || mobile.length() != 11) {
            return null;
        }
        return mobile.substring(0, 3) + "****" + mobile.substring(7);
    }

    private ApiException conflict() {
        return new ApiException(ErrorCode.STATE_CONFLICT, CONFLICT_MESSAGE);
    }
}
