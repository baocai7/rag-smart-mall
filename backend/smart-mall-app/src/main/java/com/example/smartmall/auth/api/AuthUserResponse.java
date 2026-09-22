package com.example.smartmall.auth.api;

import com.example.smartmall.auth.application.AuthenticatedUser;
import java.util.List;

public record AuthUserResponse(String id, String username, List<String> roles) {

    public AuthUserResponse {
        roles = List.copyOf(roles);
    }

    public static AuthUserResponse from(AuthenticatedUser user) {
        return new AuthUserResponse(
                Long.toUnsignedString(user.id()), user.username(), user.roles());
    }
}
