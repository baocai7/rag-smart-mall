package com.example.smartmall.auth.application;

import com.example.smartmall.auth.domain.AccountNormalizer;
import com.example.smartmall.auth.domain.MobileProtector;
import com.example.smartmall.auth.domain.ProtectedMobile;
import com.example.smartmall.auth.domain.UserIdGenerator;
import com.example.smartmall.auth.domain.UserRegistrationRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserRegistrationService {

    private static final String CUSTOMER_ROLE = "CUSTOMER";
    private static final String ACCOUNT_EXISTS_MESSAGE = "An account with the supplied credentials already exists.";

    private final UserRegistrationRepository repository;
    private final MobileProtector mobileProtector;
    private final UserIdGenerator userIdGenerator;
    private final PasswordEncoder passwordEncoder;

    public UserRegistrationService(
            UserRegistrationRepository repository,
            MobileProtector mobileProtector,
            UserIdGenerator userIdGenerator,
            PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.mobileProtector = mobileProtector;
        this.userIdGenerator = userIdGenerator;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public RegisteredUser register(RegisterUserCommand command) {
        String username = AccountNormalizer.username(command.username());
        String phone = AccountNormalizer.phone(command.phone());
        ProtectedMobile mobile = mobileProtector.protect(phone);

        if (repository.accountExists(username, mobile.lookupHash())) {
            throw accountExists();
        }

        long userId = userIdGenerator.nextId();
        long customerRoleId = repository.requireActiveRoleId(CUSTOMER_ROLE);
        String passwordHash = passwordEncoder.encode(command.password());

        try {
            repository.createUser(
                    userId,
                    username,
                    mobile.cipherText(),
                    mobile.lookupHash(),
                    passwordHash);
        } catch (DataIntegrityViolationException exception) {
            throw accountExists();
        }
        repository.assignRole(userId, customerRoleId);

        return new RegisteredUser(userId, username, List.of(CUSTOMER_ROLE));
    }

    private ApiException accountExists() {
        return new ApiException(ErrorCode.STATE_CONFLICT, ACCOUNT_EXISTS_MESSAGE);
    }
}
