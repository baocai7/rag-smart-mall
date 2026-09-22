package com.example.smartmall.admin.api;

import com.example.smartmall.auth.application.UserRoleChangeResult;
import java.util.List;

public record UserRoleResponse(String userId, List<String> roleCodes, boolean changed) {

    static UserRoleResponse from(UserRoleChangeResult result) {
        return new UserRoleResponse(
                Long.toUnsignedString(result.userId()),
                result.roleCodes().stream().sorted().toList(),
                result.changed());
    }
}
