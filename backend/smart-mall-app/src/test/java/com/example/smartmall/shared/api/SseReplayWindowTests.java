package com.example.smartmall.shared.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class SseReplayWindowTests {

    @Test
    void replaysOnlyEventsAfterLastEventId() {
        SseReplayWindow<String> window = window(Instant.parse("2026-10-09T00:00:00Z"));
        window.append(event("e0", 0));
        window.append(event("e1", 1));
        window.append(event("e2", 2));

        assertThat(window.replayAfter("e0")).extracting(SseEvent::id)
                .containsExactly("e1", "e2");
    }

    @Test
    void boundsReplayByEventCountAndKeepsNewestDuplicateId() {
        SseReplayWindow<String> window = new SseReplayWindow<>(Duration.ofMinutes(5), 2,
                Clock.fixed(Instant.parse("2026-10-09T00:00:00Z"), ZoneOffset.UTC));
        window.append(event("e0", 0));
        window.append(event("e1", 1));
        window.append(event("e1", 2));
        window.append(event("e2", 3));

        assertThat(window.replayAfter(null)).extracting(SseEvent::id)
                .containsExactly("e1", "e2");
    }

    @Test
    void expiredEventsAreNotReplayed() {
        MutableClock clock = new MutableClock(Instant.parse("2026-10-09T00:00:00Z"));
        SseReplayWindow<String> window = new SseReplayWindow<>(Duration.ofMinutes(5), 200, clock);
        window.append(event("e0", 0));
        clock.set(clock.instant().plus(Duration.ofMinutes(6)));

        assertThat(window.replayAfter(null)).isEmpty();
    }

    private SseReplayWindow<String> window(Instant now) {
        return window(Duration.ofMinutes(5), 200, now);
    }

    private SseReplayWindow<String> window(Duration age, int size, Instant now) {
        return new SseReplayWindow<>(age, size, Clock.fixed(now, ZoneOffset.UTC));
    }

    private SseEvent<String> event(String id, long sequence) {
        return new SseEvent<>(id, "token", sequence, "trace-1", "payload");
    }

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> current;

        private MutableClock(Instant initial) {
            current = new AtomicReference<>(initial);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current.get();
        }

        private void set(Instant instant) {
            current.set(instant);
        }
    }
}
