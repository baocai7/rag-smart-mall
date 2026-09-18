package com.example.smartmall.shared.trace;

import java.util.Optional;
import org.slf4j.MDC;

public final class TraceContext {

    public static final String MDC_KEY = "traceId";
    public static final String HEADER_NAME = "X-Trace-Id";
    public static final String UNAVAILABLE = "unavailable";

    private TraceContext() {
    }

    public static Optional<String> currentTraceId() {
        return Optional.ofNullable(MDC.get(MDC_KEY));
    }
}
