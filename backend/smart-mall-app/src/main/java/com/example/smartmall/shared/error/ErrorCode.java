package com.example.smartmall.shared.error;

public enum ErrorCode {
    VALIDATION_FAILED("ERR-001"),
    REQUEST_NOT_READABLE("ERR-002"),
    ACCESS_DENIED("ERR-003"),
    UNAUTHORIZED("ERR-004"),
    RESOURCE_NOT_FOUND("ERR-005"),
    STATE_CONFLICT("ERR-006"),
    BUSINESS_RULE_VIOLATION("ERR-007"),
    RATE_LIMITED("ERR-008"),
    DEPENDENCY_UNAVAILABLE("ERR-009"),
    INTERNAL_ERROR("ERR-017");

    private final String code;

    ErrorCode(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

}
