package com.example.smartmall.auth.application;

public record UserProfileView(
        long id,
        String username,
        String nickname,
        String mobileMasked,
        String status,
        long version) {
}
