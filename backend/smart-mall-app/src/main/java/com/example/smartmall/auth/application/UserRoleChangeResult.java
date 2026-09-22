package com.example.smartmall.auth.application;

import java.util.Set;

public record UserRoleChangeResult(long userId, Set<String> roleCodes, boolean changed) {

    public UserRoleChangeResult {
        roleCodes = Set.copyOf(roleCodes);
    }
}
