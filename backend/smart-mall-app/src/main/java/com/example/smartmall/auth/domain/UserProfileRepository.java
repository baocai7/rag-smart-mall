package com.example.smartmall.auth.domain;

import java.util.Optional;

public interface UserProfileRepository {

    boolean canAccessOwnProfile(long actorId);

    Optional<StoredUserProfile> findActiveById(long userId);

    boolean updateNickname(long userId, String nickname, long expectedVersion);

    record StoredUserProfile(
            long id,
            String username,
            byte[] mobileCipher,
            String nickname,
            String status,
            long version) {

        public StoredUserProfile {
            mobileCipher = mobileCipher == null ? null : mobileCipher.clone();
        }

        @Override
        public byte[] mobileCipher() {
            return mobileCipher == null ? null : mobileCipher.clone();
        }
    }
}
