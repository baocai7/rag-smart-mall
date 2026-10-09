package com.example.smartmall.shared.api;

import java.util.Set;

public final class SseStreamState {

    private static final Set<String> TERMINAL_TYPES = Set.of("done", "error");
    private long lastSequence = -1;
    private boolean terminal;

    public void accept(SseEvent<?> event) {
        if (event == null) {
            throw new IllegalArgumentException("event must not be null");
        }
        if (terminal) {
            throw new IllegalStateException("SSE stream already has a terminal event");
        }
        if (event.sequence() <= lastSequence) {
            throw new IllegalStateException("SSE sequence must increase monotonically");
        }
        lastSequence = event.sequence();
        terminal = TERMINAL_TYPES.contains(event.type());
    }

    public long lastSequence() {
        return lastSequence;
    }

    public boolean terminal() {
        return terminal;
    }
}
