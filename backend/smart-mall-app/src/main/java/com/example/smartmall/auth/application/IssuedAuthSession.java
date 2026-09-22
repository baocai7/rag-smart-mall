package com.example.smartmall.auth.application;

import java.time.Instant;

public record IssuedAuthSession(
        AuthenticatedUser user,
        String accessToken,
        long accessTokenExpiresInSeconds,
        String refreshToken,
        String csrfToken,
        Instant refreshTokenExpiresAt) {
}
