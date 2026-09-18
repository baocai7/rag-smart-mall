package com.example.smartmall.shared.api;

import com.example.smartmall.shared.trace.TraceContext;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

public record ApiResponse<T>(T data, String traceId, OffsetDateTime timestamp) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(
                data,
                TraceContext.currentTraceId().orElse(TraceContext.UNAVAILABLE),
                OffsetDateTime.now(ZoneOffset.UTC));
    }
}
