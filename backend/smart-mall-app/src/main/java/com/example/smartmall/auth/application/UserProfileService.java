package com.example.smartmall.auth.application;

import com.example.smartmall.auth.domain.MobileProtector;
import com.example.smartmall.auth.domain.UserProfileRepository;
import com.example.smartmall.auth.domain.UserProfileRepository.StoredUserProfile;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserProfileService {

    private static final String NOT_FOUND_MESSAGE = "User profile was not found.";
    private static final String CONFLICT_MESSAGE = "User profile was changed by another request.";

    private final UserProfileRepository repository;
    private final MobileProtector mobileProtector;

    public UserProfileService(UserProfileRepository repository, MobileProtector mobileProtector) {
        this.repository = repository;
        this.mobileProtector = mobileProtector;
    }

    @Transactional(readOnly = true)
    public UserProfileView get(long userId) {
        return toView(requireActive(userId));
    }

    @Transactional
    public UserProfileView update(UpdateUserProfileCommand command) {
        String nickname = normalizeNickname(command.nickname());
        StoredUserProfile current = requireActive(command.userId());
        if (current.version() != command.expectedVersion()) {
            throw conflict();
        }
        if (!repository.updateNickname(command.userId(), nickname, command.expectedVersion())) {
            throw conflict();
        }
        return get(command.userId());
    }

    private StoredUserProfile requireActive(long userId) {
        return repository.findActiveById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE));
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
