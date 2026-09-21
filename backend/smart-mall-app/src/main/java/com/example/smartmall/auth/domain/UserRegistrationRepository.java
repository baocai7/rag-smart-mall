package com.example.smartmall.auth.domain;

public interface UserRegistrationRepository {

    boolean accountExists(String normalizedUsername, byte[] mobileHash);

    long requireActiveRoleId(String roleCode);

    void createUser(
            long userId,
            String normalizedUsername,
            byte[] mobileCipher,
            byte[] mobileHash,
            String passwordHash);

    void assignRole(long userId, long roleId);
}
