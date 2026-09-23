package com.example.smartmall.auth.domain;

public enum SensitiveTextPurpose {
    ADDRESS_RECEIVER("sys_user_address.receiver"),
    ADDRESS_PHONE("sys_user_address.phone"),
    ADDRESS_DETAIL("sys_user_address.detail");

    private final String associatedData;

    SensitiveTextPurpose(String associatedData) {
        this.associatedData = associatedData;
    }

    public String associatedData() {
        return associatedData;
    }
}
