package com.example.smartmall.fulfillment.api;

import com.example.smartmall.fulfillment.application.ShipmentEventResult;
import java.time.Instant;

public record ShipmentEventResponse(
        String eventId,
        String shipmentId,
        String eventType,
        Instant eventTime,
        String location,
        String description,
        boolean visibleToUser,
        String source,
        boolean replayed) {

    public static ShipmentEventResponse from(ShipmentEventResult result) {
        var event = result.event();
        return new ShipmentEventResponse(
                Long.toString(event.id()),
                Long.toString(event.shipmentId()),
                event.eventType(),
                event.eventTime(),
                event.location(),
                event.description(),
                event.visibleToUser(),
                event.source(),
                result.replayed());
    }
}
