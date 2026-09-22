package com.example.smartmall.auth.domain;

public interface SecureTokenGenerator {

    String nextToken();

    byte[] hash(String token);
}
