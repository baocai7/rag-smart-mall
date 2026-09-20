package com.example.smartmall.shared.api;

import com.example.smartmall.shared.trace.TraceContext;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

public record ApiResponse<T>(
        String code,
        String message,
        T data,
        String traceId,
        OffsetDateTime timestamp) {

    public static final String SUCCESS_CODE = "0";
    public static final String SUCCESS_MESSAGE = "success";

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(
                SUCCESS_CODE,
                SUCCESS_MESSAGE,
                data,
                TraceContext.currentTraceId().orElse(TraceContext.UNAVAILABLE),
                OffsetDateTime.now(ZoneOffset.UTC));
    }
}
