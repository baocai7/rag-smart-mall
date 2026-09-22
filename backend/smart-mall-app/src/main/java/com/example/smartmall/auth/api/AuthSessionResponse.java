package com.example.smartmall.auth.api;

import com.example.smartmall.auth.application.IssuedAuthSession;

public record AuthSessionResponse(
        AuthUserResponse user,
        String accessToken,
        String tokenType,
        long expiresIn,
        String csrfToken) {

    private static final String BEARER = "Bearer";

    public static AuthSessionResponse from(IssuedAuthSession session) {
        return new AuthSessionResponse(
                AuthUserResponse.from(session.user()),
                session.accessToken(),
                BEARER,
                session.accessTokenExpiresInSeconds(),
                session.csrfToken());
    }
}
