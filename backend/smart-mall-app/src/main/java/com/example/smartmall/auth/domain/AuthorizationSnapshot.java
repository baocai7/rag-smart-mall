package com.example.smartmall.auth.domain;

import java.util.Set;

public record AuthorizationSnapshot(
        long userId,
        String username,
        Set<String> roles,
        Set<String> permissions) {

    public AuthorizationSnapshot {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("username must not be blank");
        }
        roles = roles == null ? Set.of() : Set.copyOf(roles);
        permissions = permissions == null ? Set.of() : Set.copyOf(permissions);
    }
}
