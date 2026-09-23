package com.example.smartmall.auth.api;

import com.example.smartmall.auth.application.UserAddressView;
import com.fasterxml.jackson.annotation.JsonProperty;

public record UserAddressResponse(
        String id,
        String receiverMasked,
        String phoneMasked,
        String provinceCode,
        String cityCode,
        String districtCode,
        String detailMasked,
        String addressLabel,
        @JsonProperty("isDefault") boolean defaultAddress) {

    static UserAddressResponse from(UserAddressView view) {
        return new UserAddressResponse(
                Long.toUnsignedString(view.id()),
                view.receiverMasked(),
                view.phoneMasked(),
                view.provinceCode(),
                view.cityCode(),
                view.districtCode(),
                view.detailMasked(),
                view.addressLabel(),
                view.defaultAddress());
    }
}
