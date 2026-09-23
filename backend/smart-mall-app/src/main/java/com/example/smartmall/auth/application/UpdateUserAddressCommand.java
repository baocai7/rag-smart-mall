package com.example.smartmall.auth.application;

public record UpdateUserAddressCommand(
        long userId,
        long addressId,
        String receiver,
        String phone,
        String provinceCode,
        String cityCode,
        String districtCode,
        String detail,
        String addressLabel) {
}
