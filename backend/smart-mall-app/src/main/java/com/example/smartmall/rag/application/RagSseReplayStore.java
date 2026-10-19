package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.RagSseEvent;
import java.util.List;

/** Short-lived replay boundary for one RAG stream; it never stores conversation facts. */
public interface RagSseReplayStore {

    void append(RagSseEvent event);

    List<RagSseEvent> replayAfter(String traceId, String lastEventId);

    static RagSseReplayStore noop() {
        return new RagSseReplayStore() {
            @Override
            public void append(RagSseEvent event) {
            }

            @Override
            public List<RagSseEvent> replayAfter(String traceId, String lastEventId) {
                return List.of();
            }
        };
    }
}
