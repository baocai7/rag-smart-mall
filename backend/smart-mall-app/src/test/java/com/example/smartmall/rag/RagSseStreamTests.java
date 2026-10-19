package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.rag.domain.RagSseEvent;
import com.example.smartmall.rag.domain.RagSseEventType;
import com.example.smartmall.rag.domain.RagSseStream;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RagSseStreamTests {

    private static final String TRACE_ID = "01K80000000000000000000031";

    @Test
    void acceptsContractOrderAndAllowsOnlyOneTerminalEvent() {
        RagSseStream stream = new RagSseStream();
        stream.append(event("01K80000000000000000000032", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "s-1", "messageId", "m-1")));
        stream.append(event("01K80000000000000000000033", RagSseEventType.STATUS, 1,
                Map.of("stage", "RETRIEVING")));
        stream.append(event("01K80000000000000000000034", RagSseEventType.RETRIEVAL, 2,
                Map.of("count", 2, "durationMs", 15)));
        stream.append(event("01K80000000000000000000035", RagSseEventType.STATUS, 3,
                Map.of("stage", "GENERATING")));
        stream.append(event("01K80000000000000000000036", RagSseEventType.DONE, 4,
                Map.of("status", "COMPLETED", "messageId", "m-1", "durationMs", 22)));

        assertThat(stream.terminal()).isTrue();
        assertThat(stream.snapshot()).extracting(RagSseEvent::type)
                .containsExactly(RagSseEventType.ACCEPTED, RagSseEventType.STATUS,
                        RagSseEventType.RETRIEVAL, RagSseEventType.STATUS, RagSseEventType.DONE);
        assertThatThrownBy(() -> stream.append(event("01K80000000000000000000037", RagSseEventType.ERROR, 5,
                Map.of("code", "LATE", "message", "late", "retryable", false))))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).errorCode())
                .isEqualTo(ErrorCode.STATE_CONFLICT);
    }

    @Test
    void rejectsWrongFirstEventDuplicateSequenceMissingFieldsAndSecrets() {
        RagSseStream stream = new RagSseStream();
        assertThatThrownBy(() -> stream.append(event("01K80000000000000000000037", RagSseEventType.STATUS, 0,
                Map.of("stage", "RETRIEVING")))).isInstanceOf(ApiException.class);
        stream.append(event("01K80000000000000000000038", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "s-1", "messageId", "m-1")));
        assertThatThrownBy(() -> stream.append(event("01K80000000000000000000039", RagSseEventType.TOKEN, 0,
                Map.of("sequence", 0, "text", "x")))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> stream.append(event("01K8000000000000000000003A", RagSseEventType.TOKEN, 1,
                Map.of("sequence", 1, "text", "x", "apiKey", "secret")))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> stream.append(event("01K8000000000000000000003B", RagSseEventType.STATUS, 1,
                Map.of("stage", "UNKNOWN")))).isInstanceOf(ApiException.class);
    }

    @Test
    void requiresUlidTraceIdAndTypedDoneStatus() {
        RagSseStream stream = new RagSseStream();
        assertThatThrownBy(() -> stream.append(new RagSseEvent("event", RagSseEventType.ACCEPTED, 0,
                "trace", Map.of("sessionId", "s", "messageId", "m")))).isInstanceOf(ApiException.class);
        stream.append(event("01K8000000000000000000003C", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "s", "messageId", "m")));
        assertThatThrownBy(() -> stream.append(event("01K8000000000000000000003D", RagSseEventType.DONE, 1,
                Map.of("status", "FAILED", "messageId", "m", "durationMs", 1)))).isInstanceOf(ApiException.class);
    }

    @Test
    void acceptsCitationWithoutOptionalPageOrProductFields() {
        RagSseStream stream = new RagSseStream();
        stream.append(event("01K8000000000000000000003E", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "s-1", "messageId", "m-1")));
        stream.append(event("01K8000000000000000000003F", RagSseEventType.STATUS, 1,
                Map.of("stage", "RETRIEVING")));
        stream.append(event("01K80000000000000000000040", RagSseEventType.RETRIEVAL, 2,
                Map.of("count", 1, "durationMs", 1)));
        stream.append(event("01K80000000000000000000041", RagSseEventType.STATUS, 3,
                Map.of("stage", "GENERATING")));
        stream.append(event("01K80000000000000000000042", RagSseEventType.CITATION, 4,
                Map.of("index", 1, "sourceId", "10", "sourceTitle", "Return policy", "quote", "Seven days")));
        stream.append(event("01K80000000000000000000043", RagSseEventType.DONE, 5,
                Map.of("status", "COMPLETED", "messageId", "m-1", "durationMs", 1)));

        assertThat(stream.terminal()).isTrue();
    }

    private RagSseEvent event(String eventId, RagSseEventType type, long sequence, Map<String, Object> data) {
        return new RagSseEvent(eventId, type, sequence, TRACE_ID, data);
    }
}
