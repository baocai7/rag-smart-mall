package com.example.smartmall.auth.api;

import com.example.smartmall.auth.application.RegisteredUser;
import java.util.List;

public record RegistrationResponse(User user) {

    public static RegistrationResponse from(RegisteredUser registeredUser) {
        return new RegistrationResponse(new User(
                Long.toUnsignedString(registeredUser.id()),
                registeredUser.username(),
                registeredUser.roles()));
    }

    public record User(String id, String username, List<String> roles) {

        public User {
            roles = List.copyOf(roles);
        }
    }
}
