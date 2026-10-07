package com.example.smartmall.fulfillment.application;

import java.time.Instant;

public record AppendShipmentEventCommand(
        String shipmentId,
        String eventType,
        Instant eventTime,
        String location,
        String description,
        boolean visibleToUser) {
}
