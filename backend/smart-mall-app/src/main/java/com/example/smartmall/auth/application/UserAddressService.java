package com.example.smartmall.auth.application;

import com.example.smartmall.auth.domain.AccountNormalizer;
import com.example.smartmall.auth.domain.SensitiveTextProtector;
import com.example.smartmall.auth.domain.SensitiveTextPurpose;
import com.example.smartmall.auth.domain.SensitiveValueHasher;
import com.example.smartmall.auth.domain.UserAddressIdGenerator;
import com.example.smartmall.auth.domain.UserAddressRepository;
import com.example.smartmall.auth.domain.UserAddressRepository.StoredUserAddress;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserAddressService {

    private static final String NOT_FOUND_MESSAGE = "Address was not found.";

    private final UserAddressRepository repository;
    private final UserAddressIdGenerator idGenerator;
    private final SensitiveTextProtector textProtector;
    private final SensitiveValueHasher valueHasher;

    public UserAddressService(
            UserAddressRepository repository,
            UserAddressIdGenerator idGenerator,
            SensitiveTextProtector textProtector,
            SensitiveValueHasher valueHasher) {
        this.repository = repository;
        this.idGenerator = idGenerator;
        this.textProtector = textProtector;
        this.valueHasher = valueHasher;
    }

    @Transactional(readOnly = true)
    public List<UserAddressView> list(long userId) {
        return repository.findActiveByOwner(userId).stream().map(this::toView).toList();
    }

    @Transactional
    public UserAddressView create(CreateUserAddressCommand command) {
        requireActiveUser(command.userId());
        boolean makeDefault = command.defaultAddress() || !repository.hasActiveAddress(command.userId());
        if (makeDefault) {
            repository.clearDefault(command.userId());
        }

        StoredUserAddress address = protectedAddress(
                idGenerator.nextId(), command.userId(), command.receiver(), command.phone(),
                command.provinceCode(), command.cityCode(), command.districtCode(),
                command.detail(), command.addressLabel(), makeDefault);
        repository.create(address);
        return toView(address);
    }

    @Transactional
    public UserAddressView update(UpdateUserAddressCommand command) {
        requireActiveUser(command.userId());
        StoredUserAddress existing = requireOwnedAddress(command.userId(), command.addressId());
        StoredUserAddress replacement = protectedAddress(
                existing.id(), existing.userId(), command.receiver(), command.phone(),
                command.provinceCode(), command.cityCode(), command.districtCode(),
                command.detail(), command.addressLabel(), existing.defaultAddress());
        repository.update(
                command.userId(), command.addressId(), replacement.receiverCipher(),
                replacement.phoneCipher(), replacement.phoneHash(), replacement.provinceCode(),
                replacement.cityCode(), replacement.districtCode(), replacement.detailCipher(),
                replacement.addressLabel());
        return toView(replacement);
    }

    @Transactional
    public UserAddressView setDefault(long userId, long addressId) {
        requireActiveUser(userId);
        StoredUserAddress address = requireOwnedAddress(userId, addressId);
        if (!address.defaultAddress()) {
            repository.clearDefault(userId);
            repository.makeDefault(userId, addressId);
            address = copyWithDefault(address);
        }
        return toView(address);
    }

    @Transactional
    public void delete(long userId, long addressId) {
        requireActiveUser(userId);
        StoredUserAddress address = requireOwnedAddress(userId, addressId);
        repository.softDelete(userId, addressId);
        if (address.defaultAddress()) {
            repository.findReplacementDefault(userId, addressId)
                    .ifPresent(replacementId -> repository.makeDefault(userId, replacementId));
        }
    }

    /**
     * Reveals immutable order-address cipher columns for API responses.
     */
    public OwnedAddressPlaintext revealAddressSnapshot(
            byte[] receiverCipher,
            byte[] phoneCipher,
            byte[] detailCipher,
            String provinceCode,
            String cityCode,
            String districtCode) {
        return new OwnedAddressPlaintext(
                textProtector.reveal(SensitiveTextPurpose.ADDRESS_RECEIVER, receiverCipher),
                textProtector.reveal(SensitiveTextPurpose.ADDRESS_PHONE, phoneCipher),
                provinceCode,
                cityCode,
                districtCode,
                textProtector.reveal(SensitiveTextPurpose.ADDRESS_DETAIL, detailCipher));
    }

    /**
     * Reveals only the masked subset required by fulfillment queue screens.
     */
    public OwnedAddressPlaintext revealMaskedAddressSnapshot(
            byte[] receiverCipher,
            byte[] phoneCipher,
            byte[] detailCipher,
            String provinceCode,
            String cityCode,
            String districtCode) {
        OwnedAddressPlaintext plaintext = revealAddressSnapshot(
                receiverCipher, phoneCipher, detailCipher,
                provinceCode, cityCode, districtCode);
        return new OwnedAddressPlaintext(
                maskReceiver(plaintext.receiver()),
                maskPhone(plaintext.phone()),
                plaintext.province(),
                plaintext.city(),
                plaintext.district(),
                maskDetail(plaintext.detail()));
    }

    /**
     * Protects immutable order-address values for application-layer fixtures and order creation.
     */
    public ProtectedAddressSnapshot protectAddressSnapshot(
            String receiver, String phone, String detail) {
        String normalizedPhone = AccountNormalizer.phone(phone);
        return new ProtectedAddressSnapshot(
                textProtector.protect(
                        SensitiveTextPurpose.ADDRESS_RECEIVER, receiver.trim()),
                textProtector.protect(
                        SensitiveTextPurpose.ADDRESS_PHONE, normalizedPhone),
                textProtector.protect(
                        SensitiveTextPurpose.ADDRESS_DETAIL, detail.trim()));
    }

    public record OwnedAddressPlaintext(
            String receiver,
            String phone,
            String province,
            String city,
            String district,
            String detail) {
    }

    public record ProtectedAddressSnapshot(
            byte[] receiverCipher,
            byte[] phoneCipher,
            byte[] detailCipher) {

        public ProtectedAddressSnapshot {
            receiverCipher = receiverCipher.clone();
            phoneCipher = phoneCipher.clone();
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
        public byte[] detailCipher() {
            return detailCipher.clone();
        }
    }

    private StoredUserAddress protectedAddress(
            long addressId,
            long userId,
            String receiver,
            String phone,
            String provinceCode,
            String cityCode,
            String districtCode,
            String detail,
            String addressLabel,
            boolean defaultAddress) {
        String normalizedPhone = AccountNormalizer.phone(phone);
        return new StoredUserAddress(
                addressId,
                userId,
                textProtector.protect(SensitiveTextPurpose.ADDRESS_RECEIVER, receiver.trim()),
                textProtector.protect(SensitiveTextPurpose.ADDRESS_PHONE, normalizedPhone),
                valueHasher.hash(normalizedPhone),
                provinceCode.trim(),
                cityCode.trim(),
                districtCode.trim(),
                textProtector.protect(SensitiveTextPurpose.ADDRESS_DETAIL, detail.trim()),
                normalizeLabel(addressLabel),
                defaultAddress);
    }

    private UserAddressView toView(StoredUserAddress address) {
        String receiver = textProtector.reveal(
                SensitiveTextPurpose.ADDRESS_RECEIVER, address.receiverCipher());
        String phone = textProtector.reveal(
                SensitiveTextPurpose.ADDRESS_PHONE, address.phoneCipher());
        String detail = textProtector.reveal(
                SensitiveTextPurpose.ADDRESS_DETAIL, address.detailCipher());
        return new UserAddressView(
                address.id(),
                maskReceiver(receiver),
                maskPhone(phone),
                address.provinceCode(),
                address.cityCode(),
                address.districtCode(),
                maskDetail(detail),
                address.addressLabel(),
                address.defaultAddress());
    }

    private void requireActiveUser(long userId) {
        if (!repository.lockActiveUser(userId)) {
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
        }
    }

    private StoredUserAddress requireOwnedAddress(long userId, long addressId) {
        return repository.lockActiveByOwner(userId, addressId)
                .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE));
    }

    private StoredUserAddress copyWithDefault(StoredUserAddress address) {
        return new StoredUserAddress(
                address.id(), address.userId(), address.receiverCipher(), address.phoneCipher(),
                address.phoneHash(), address.provinceCode(), address.cityCode(),
                address.districtCode(), address.detailCipher(), address.addressLabel(), true);
    }

    private String normalizeLabel(String label) {
        if (label == null || label.isBlank()) {
            return null;
        }
        return label.trim();
    }

    private String maskReceiver(String receiver) {
        int[] codePoints = receiver.codePoints().toArray();
        if (codePoints.length <= 1) {
            return "*";
        }
        return new String(codePoints, 0, 1) + "*".repeat(codePoints.length - 1);
    }

    private String maskPhone(String phone) {
        if (phone.length() != 11) {
            return "***********";
        }
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }

    private String maskDetail(String detail) {
        int[] codePoints = detail.codePoints().toArray();
        int visible = Math.min(3, codePoints.length);
        return new String(codePoints, 0, visible) + "***";
    }
}
