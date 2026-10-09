package com.example.smartmall.shared.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SseStreamStateTests {

    @Test
    void acceptsIncreasingEventsStartingAtZero() {
        SseStreamState state = new SseStreamState();

        state.accept(event("accepted", 0));
        state.accept(event("token", 2));

        assertThat(state.lastSequence()).isEqualTo(2);
        assertThat(state.terminal()).isFalse();
    }

    @Test
    void rejectsDuplicateOrBackwardSequence() {
        SseStreamState state = new SseStreamState();
        state.accept(event("status", 1));

        assertThatThrownBy(() -> state.accept(event("token", 1)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> state.accept(event("token", 0)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void allowsOnlyOneTerminalEvent() {
        SseStreamState state = new SseStreamState();
        state.accept(event("done", 0));

        assertThat(state.terminal()).isTrue();
        assertThatThrownBy(() -> state.accept(event("error", 1)))
                .isInstanceOf(IllegalStateException.class);
    }

    private SseEvent<String> event(String type, long sequence) {
        return new SseEvent<>("event-" + sequence, type, sequence, "trace-1", "payload");
    }
}
