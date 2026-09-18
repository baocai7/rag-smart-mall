package com.example.smartmall.shared.error;

import com.example.smartmall.shared.trace.TraceContext;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

public record ApiErrorResponse(
        String code,
        String message,
        List<FieldViolation> fieldErrors,
        String traceId,
        OffsetDateTime timestamp) {

    public ApiErrorResponse {
        fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
    }

    public static ApiErrorResponse of(ErrorCode errorCode, String message) {
        return of(errorCode, message, List.of());
    }

    public static ApiErrorResponse of(
            ErrorCode errorCode,
            String message,
            List<FieldViolation> fieldErrors) {
        return new ApiErrorResponse(
                errorCode.code(),
                message,
                fieldErrors,
                TraceContext.currentTraceId().orElse(TraceContext.UNAVAILABLE),
                OffsetDateTime.now(ZoneOffset.UTC));
    }
}
