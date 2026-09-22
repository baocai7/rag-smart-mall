package com.example.smartmall.auth.api;

import com.example.smartmall.auth.application.AuthenticatedUser;
import java.util.List;

public record LoginResponse(User user) {

    public static LoginResponse from(AuthenticatedUser authenticatedUser) {
        return new LoginResponse(new User(
                Long.toUnsignedString(authenticatedUser.id()),
                authenticatedUser.username(),
                authenticatedUser.roles()));
    }

    public record User(String id, String username, List<String> roles) {

        public User {
            roles = List.copyOf(roles);
        }
    }
}
