package com.example.smartmall.auth.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateUserAddressRequest(
        @NotBlank @Size(max = 50) String receiver,
        @NotBlank @Pattern(regexp = "^1\\d{10}$") String phone,
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{1,16}$") String provinceCode,
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{1,16}$") String cityCode,
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{1,16}$") String districtCode,
        @NotBlank @Size(max = 200) String detail,
        @Size(max = 32) String addressLabel,
        @JsonProperty("isDefault") boolean defaultAddress) {
}
