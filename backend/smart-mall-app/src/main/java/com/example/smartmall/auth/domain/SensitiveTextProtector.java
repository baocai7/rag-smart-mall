package com.example.smartmall.auth.domain;

public interface SensitiveTextProtector {

    byte[] protect(SensitiveTextPurpose purpose, String plaintext);

    String reveal(SensitiveTextPurpose purpose, byte[] protectedValue);
}
