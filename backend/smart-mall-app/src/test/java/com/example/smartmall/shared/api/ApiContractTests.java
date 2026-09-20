package com.example.smartmall.shared.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.shared.trace.TraceContext;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class ApiContractTests {

    @Test
    void successEnvelopeUsesFrozenCodeMessageAndTrace() {
        String traceId = "01J00000000000000000000000";
        MDC.put(TraceContext.MDC_KEY, traceId);
        try {
            ApiResponse<Map<String, String>> response = ApiResponse.ok(Map.of("status", "ready"));

            assertThat(response.code()).isEqualTo("0");
            assertThat(response.message()).isEqualTo("success");
            assertThat(response.data()).containsEntry("status", "ready");
            assertThat(response.traceId()).isEqualTo(traceId);
            assertThat(response.timestamp()).isNotNull();
        } finally {
            MDC.remove(TraceContext.MDC_KEY);
        }
    }

    @Test
    void sseEnvelopeRejectsInvalidSequenceAndBlankIdentity() {
        assertThatThrownBy(() -> new SseEvent<>("event-1", "token", -1, "trace-1", Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("sequence");
        assertThatThrownBy(() -> new SseEvent<>(" ", "done", 1, "trace-1", Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("id");
    }

    @Test
    void pageEnvelopeRejectsInvalidMetadata() {
        assertThatThrownBy(() -> new com.example.smartmall.shared.pagination.PageResponse<>(
                        java.util.List.of(), -1, 20, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
