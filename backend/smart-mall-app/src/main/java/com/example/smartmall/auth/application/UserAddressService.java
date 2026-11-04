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
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserAddressService {

    private static final String NOT_FOUND_MESSAGE = "Address was not found.";

    private final UserAddressRepository repository;
    private final UserAddressIdGenerator idGenerator;
    private final SensitiveTextProtector textProtector;
    private final SensitiveValueHasher valueHasher;
    private final CurrentPrincipalProvider principals;

    public UserAddressService(
            UserAddressRepository repository,
            UserAddressIdGenerator idGenerator,
            SensitiveTextProtector textProtector,
            SensitiveValueHasher valueHasher,
            CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.idGenerator = idGenerator;
        this.textProtector = textProtector;
        this.valueHasher = valueHasher;
        this.principals = principals;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    public List<UserAddressView> list() {
        try {
            long actor = authorize();
            var rows = repository.findActiveByOwner(actor);
            recheck(actor);
            return rows.stream().map(this::toView).toList();
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public UserAddressView create(CreateUserAddressCommand command) {
        try {
            long actor = authorize();
            if (actor != command.userId()) {
                throw denied();
            }
            if (!repository.lockActiveUser(actor)) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            boolean makeDefault = command.defaultAddress() || !repository.hasActiveAddress(actor);
            if (makeDefault) {
                repository.clearDefault(actor);
            }
            StoredUserAddress address = protectedAddress(
                    idGenerator.nextId(), actor, command.receiver(), command.phone(),
                    command.provinceCode(), command.cityCode(), command.districtCode(),
                    command.detail(), command.addressLabel(), makeDefault);
            repository.create(address);
            recheck(actor);
            return toView(address);
        } catch (DataAccessException | TransactionException exception) {
            throw writeUnavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public UserAddressView update(UpdateUserAddressCommand command) {
        try {
            long actor = authorize();
            if (actor != command.userId()) {
                throw denied();
            }
            if (!repository.lockActiveUser(actor)) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            StoredUserAddress existing = repository.lockActiveByOwner(actor, command.addressId()).orElse(null);
            if (existing == null) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            StoredUserAddress replacement = protectedAddress(
                    existing.id(), actor, command.receiver(), command.phone(),
                    command.provinceCode(), command.cityCode(), command.districtCode(),
                    command.detail(), command.addressLabel(), existing.defaultAddress());
            repository.update(
                    actor, command.addressId(), replacement.receiverCipher(),
                    replacement.phoneCipher(), replacement.phoneHash(), replacement.provinceCode(),
                    replacement.cityCode(), replacement.districtCode(), replacement.detailCipher(),
                    replacement.addressLabel());
            recheck(actor);
            return toView(replacement);
        } catch (DataAccessException | TransactionException exception) {
            throw writeUnavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public UserAddressView setDefault(long userId, long addressId) {
        try {
            long actor = authorize();
            if (actor != userId) {
                throw denied();
            }
            if (!repository.lockActiveUser(actor)) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            StoredUserAddress address = repository.lockActiveByOwner(actor, addressId).orElse(null);
            if (address == null) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            if (!address.defaultAddress()) {
                repository.clearDefault(actor);
                repository.makeDefault(actor, addressId);
                address = copyWithDefault(address);
            }
            recheck(actor);
            return toView(address);
        } catch (DataAccessException | TransactionException exception) {
            throw writeUnavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public void delete(long userId, long addressId) {
        try {
            long actor = authorize();
            if (actor != userId) {
                throw denied();
            }
            if (!repository.lockActiveUser(actor)) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            StoredUserAddress address = repository.lockActiveByOwner(actor, addressId).orElse(null);
            if (address == null) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            repository.softDelete(actor, addressId);
            if (address.defaultAddress()) {
                repository.findReplacementDefault(actor, addressId)
                        .ifPresent(replacementId -> repository.makeDefault(actor, replacementId));
            }
            recheck(actor);
        } catch (DataAccessException | TransactionException exception) {
            throw writeUnavailable();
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

    private long authorize() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        try {
            if (!repository.canAccessOwnAddresses(actor)) {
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
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current customer address permission is required.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Address list is currently unavailable.");
    }

    private ApiException writeUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Address write is currently unavailable.");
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
