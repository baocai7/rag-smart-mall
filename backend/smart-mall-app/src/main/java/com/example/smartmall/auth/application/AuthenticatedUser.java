package com.example.smartmall.auth.application;

import java.util.List;

public record AuthenticatedUser(long id, String username, List<String> roles) {

    public AuthenticatedUser {
        roles = List.copyOf(roles);
    }
}
