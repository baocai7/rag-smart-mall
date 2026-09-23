package com.example.smartmall.auth.domain;

public interface MobileProtector {

    ProtectedMobile protect(String normalizedPhone);

    String reveal(byte[] cipherText);
}
