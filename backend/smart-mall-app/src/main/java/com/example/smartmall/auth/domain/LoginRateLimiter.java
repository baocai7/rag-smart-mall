package com.example.smartmall.auth.domain;

public interface LoginRateLimiter {

    void checkAllowed(String clientAddress, String normalizedAccount);
}
