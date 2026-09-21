package com.example.smartmall.auth.domain;

public interface SensitiveValueHasher {

    byte[] hash(String normalizedValue);
}
