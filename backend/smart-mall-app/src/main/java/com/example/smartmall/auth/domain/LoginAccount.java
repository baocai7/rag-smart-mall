package com.example.smartmall.auth.domain;

import java.time.LocalDateTime;

public record LoginAccount(
        long id,
        String username,
        String passwordHash,
        String status,
        int failedLoginCount,
        LocalDateTime failedLoginWindowStartedAt,
        LocalDateTime lockedUntil) {
}
