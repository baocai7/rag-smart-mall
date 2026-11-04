package com.example.smartmall.auth.domain;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

public interface UserAddressRepository {

    boolean lockActiveUser(long userId);

    boolean canAccessOwnAddresses(long actorId);

    boolean hasActiveAddress(long userId);

    List<StoredUserAddress> findActiveByOwner(long userId);

    Optional<StoredUserAddress> lockActiveByOwner(long userId, long addressId);

    void clearDefault(long userId);

    void create(StoredUserAddress address);

    void update(
            long userId,
            long addressId,
            byte[] receiverCipher,
            byte[] phoneCipher,
            byte[] phoneHash,
            String provinceCode,
            String cityCode,
            String districtCode,
            byte[] detailCipher,
            String addressLabel);

    void makeDefault(long userId, long addressId);

    void softDelete(long userId, long addressId);

    OptionalLong findReplacementDefault(long userId, long excludedAddressId);

    record StoredUserAddress(
            long id,
            long userId,
            byte[] receiverCipher,
            byte[] phoneCipher,
            byte[] phoneHash,
            String provinceCode,
            String cityCode,
            String districtCode,
            byte[] detailCipher,
            String addressLabel,
            boolean defaultAddress) {

        public StoredUserAddress {
            receiverCipher = receiverCipher.clone();
            phoneCipher = phoneCipher.clone();
            phoneHash = phoneHash.clone();
            detailCipher = detailCipher.clone();
        }

        @Override
        public byte[] receiverCipher() {
            return receiverCipher.clone();
        }

        @Override
        public byte[] phoneCipher() {
            return phoneCipher.clone();
        }

        @Override
        public byte[] phoneHash() {
            return phoneHash.clone();
        }

        @Override
        public byte[] detailCipher() {
            return detailCipher.clone();
        }
    }
}
