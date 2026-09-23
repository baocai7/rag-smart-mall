package com.example.smartmall.auth.api;

import com.example.smartmall.auth.application.UserProfileView;

public record UserProfileResponse(
        String id,
        String username,
        String nickname,
        String mobileMasked,
        String status,
        long version) {

    public static UserProfileResponse from(UserProfileView view) {
        return new UserProfileResponse(
                Long.toUnsignedString(view.id()),
                view.username(),
                view.nickname(),
                view.mobileMasked(),
                view.status(),
                view.version());
    }
}
