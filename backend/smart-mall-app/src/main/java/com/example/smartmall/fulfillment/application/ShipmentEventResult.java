package com.example.smartmall.fulfillment.application;

import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.ShipmentEvent;

public record ShipmentEventResult(ShipmentEvent event, boolean replayed) {
}
