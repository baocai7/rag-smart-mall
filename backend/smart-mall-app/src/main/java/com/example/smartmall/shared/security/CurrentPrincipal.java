package com.example.smartmall.shared.security;

import java.util.Set;

public record CurrentPrincipal(
        long userId,
        Set<String> roles,
        Set<String> permissions) {

    public CurrentPrincipal {
        roles = roles == null ? Set.of() : Set.copyOf(roles);
        permissions = permissions == null ? Set.of() : Set.copyOf(permissions);
    }

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }
}
