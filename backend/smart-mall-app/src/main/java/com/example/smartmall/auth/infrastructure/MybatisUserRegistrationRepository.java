package com.example.smartmall.auth.infrastructure;

import com.example.smartmall.auth.domain.UserRegistrationRepository;
import org.springframework.stereotype.Repository;

@Repository
public class MybatisUserRegistrationRepository implements UserRegistrationRepository {

    private final UserRegistrationMapper mapper;

    public MybatisUserRegistrationRepository(UserRegistrationMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public boolean accountExists(String normalizedUsername, byte[] mobileHash) {
        return mapper.countActiveAccounts(normalizedUsername, mobileHash) > 0;
    }

    @Override
    public long requireActiveRoleId(String roleCode) {
        Long roleId = mapper.findActiveRoleId(roleCode);
        if (roleId == null) {
            throw new IllegalStateException("Required active role is missing: " + roleCode);
        }
        return roleId;
    }

    @Override
    public void createUser(
            long userId,
            String normalizedUsername,
            byte[] mobileCipher,
            byte[] mobileHash,
            String passwordHash) {
        requireSingleRow(mapper.insertUser(
                userId,
                normalizedUsername,
                mobileCipher,
                mobileHash,
                passwordHash), "user");
    }

    @Override
    public void assignRole(long userId, long roleId) {
        requireSingleRow(mapper.insertUserRole(userId, roleId), "user role");
    }

    private void requireSingleRow(int affectedRows, String operation) {
        if (affectedRows != 1) {
            throw new IllegalStateException("Expected one row while creating " + operation);
        }
    }
}
