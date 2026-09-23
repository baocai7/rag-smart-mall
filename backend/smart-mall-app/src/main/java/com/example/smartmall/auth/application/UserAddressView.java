package com.example.smartmall.auth.application;

public record UserAddressView(
        long id,
        String receiverMasked,
        String phoneMasked,
        String provinceCode,
        String cityCode,
        String districtCode,
        String detailMasked,
        String addressLabel,
        boolean defaultAddress) {
}
