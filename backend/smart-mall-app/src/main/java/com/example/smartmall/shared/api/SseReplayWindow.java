package com.example.smartmall.shared.api;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public final class SseReplayWindow<T> {

    private final Duration maxAge;
    private final int maxEvents;
    private final Clock clock;
    private final Deque<StoredEvent<T>> events = new ArrayDeque<>();

    public SseReplayWindow(Duration maxAge, int maxEvents, Clock clock) {
        if (maxAge == null || maxAge.isNegative() || maxAge.isZero()) {
            throw new IllegalArgumentException("maxAge must be positive");
        }
        if (maxEvents <= 0) {
            throw new IllegalArgumentException("maxEvents must be positive");
        }
        this.maxAge = maxAge;
        this.maxEvents = maxEvents;
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    public void append(SseEvent<T> event) {
        if (event == null) {
            throw new IllegalArgumentException("event must not be null");
        }
        purgeExpired();
        events.removeIf(item -> item.event().id().equals(event.id()));
        events.addLast(new StoredEvent<>(event, Instant.now(clock)));
        while (events.size() > maxEvents) {
            events.removeFirst();
        }
    }

    public List<SseEvent<T>> replayAfter(String lastEventId) {
        purgeExpired();
        if (lastEventId == null || lastEventId.isBlank()) {
            return events.stream().map(StoredEvent::event).toList();
        }
        boolean found = false;
        List<SseEvent<T>> replay = new ArrayList<>();
        for (StoredEvent<T> stored : events) {
            if (found) {
                replay.add(stored.event());
            } else if (stored.event().id().equals(lastEventId)) {
                found = true;
            }
        }
        return List.copyOf(replay);
    }

    private void purgeExpired() {
        Instant cutoff = Instant.now(clock).minus(maxAge);
        while (!events.isEmpty() && events.peekFirst().storedAt().isBefore(cutoff)) {
            events.removeFirst();
        }
    }

    private record StoredEvent<T>(SseEvent<T> event, Instant storedAt) {
    }
}
