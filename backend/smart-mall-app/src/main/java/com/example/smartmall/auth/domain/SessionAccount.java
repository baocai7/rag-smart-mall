package com.example.smartmall.auth.domain;

import java.util.List;

public record SessionAccount(long id, String username, List<String> roles) {

    public SessionAccount {
        roles = List.copyOf(roles);
    }
}
