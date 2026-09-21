package com.example.smartmall.auth.application;

import java.util.Objects;

public record RegisterUserCommand(String username, String phone, String password) {

    public RegisterUserCommand {
        Objects.requireNonNull(username, "username");
        Objects.requireNonNull(phone, "phone");
        Objects.requireNonNull(password, "password");
    }
}
