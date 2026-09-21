package com.example.smartmall.auth.domain;

import java.time.Duration;

public record LoginPolicy(
        int maxFailures,
        Duration failureWindow,
        Duration lockDuration,
        int ipMaxAttempts,
        int accountMaxAttempts,
        Duration rateWindow) {

    public LoginPolicy {
        if (maxFailures < 1 || ipMaxAttempts < 1 || accountMaxAttempts < 1) {
            throw new IllegalArgumentException("Login limits must be positive");
        }
        if (failureWindow.isNegative() || failureWindow.isZero()
                || lockDuration.isNegative() || lockDuration.isZero()
                || rateWindow.isNegative() || rateWindow.isZero()) {
            throw new IllegalArgumentException("Login durations must be positive");
        }
    }
}
