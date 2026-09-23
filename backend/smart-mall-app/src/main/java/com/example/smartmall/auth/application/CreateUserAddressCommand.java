package com.example.smartmall.auth.application;

public record CreateUserAddressCommand(
        long userId,
        String receiver,
        String phone,
        String provinceCode,
        String cityCode,
        String districtCode,
        String detail,
        String addressLabel,
        boolean defaultAddress) {
}
