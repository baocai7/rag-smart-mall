package com.example.smartmall.auth.application;

public record LoginUserCommand(
        String account,
        String password,
        String clientAddress) {
}
