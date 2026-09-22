package com.example.smartmall.auth.domain;

import java.time.Instant;

public record AccessToken(String value, Instant expiresAt) {
}
