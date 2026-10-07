package com.example.smartmall.fulfillment.application;

import java.time.Instant;
import java.util.List;

public record ShipmentTimelineView(
        String company,
        String trackingNo,
        List<Event> events) {

    public ShipmentTimelineView {
        events = List.copyOf(events);
    }

    public record Event(
            String status,
            String label,
            Instant at,
            String source) {
    }
}
