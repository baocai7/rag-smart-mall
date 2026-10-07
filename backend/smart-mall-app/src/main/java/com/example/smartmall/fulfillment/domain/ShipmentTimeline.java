package com.example.smartmall.fulfillment.domain;

import java.time.Instant;
import java.util.List;

public record ShipmentTimeline(
        String company,
        String trackingNo,
        List<Event> events) {

    public ShipmentTimeline {
        events = List.copyOf(events);
    }

    public record Event(
            String status,
            String label,
            Instant at,
            String source) {
    }
}
