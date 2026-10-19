package com.example.smartmall.rag.application;

import java.time.Duration;
import org.springframework.stereotype.Component;

/** Injectable seam for creating SSE transports and testing the orchestration boundary. */
@Component
public class RagSseEmitterFactory {

    public RagSseEmitterBridge open(Duration timeout) {
        return RagSseEmitterBridge.open(timeout);
    }

    public RagSseEmitterBridge open(Duration timeout, RagSseReplayStore replayStore) {
        return RagSseEmitterBridge.open(timeout, replayStore);
    }
}
