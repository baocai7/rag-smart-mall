package com.example.smartmall.auth.application;

import java.util.List;

public record RegisteredUser(long id, String username, List<String> roles) {

    public RegisteredUser {
        roles = List.copyOf(roles);
    }
}
