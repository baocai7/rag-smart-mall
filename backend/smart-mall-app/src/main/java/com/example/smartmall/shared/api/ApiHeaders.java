package com.example.smartmall.shared.api;

public final class ApiHeaders {

    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    public static final String IDEMPOTENT_REPLAYED = "Idempotent-Replayed";
    public static final String CSRF_TOKEN = "X-CSRF-Token";

    private ApiHeaders() {
    }
}
