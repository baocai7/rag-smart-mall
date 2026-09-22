package com.example.smartmall.auth.domain;

import java.util.List;

public interface AccessTokenIssuer {

    AccessToken issue(long userId, String username, List<String> roles);
}
