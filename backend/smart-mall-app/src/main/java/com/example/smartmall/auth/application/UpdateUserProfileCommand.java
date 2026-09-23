package com.example.smartmall.auth.application;

public record UpdateUserProfileCommand(long userId, String nickname, long expectedVersion) {
}
