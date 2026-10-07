package com.example.smartmall.fulfillment.application;

public record ShipFulfillmentCommand(
        String shipmentId,
        String carrierCode,
        String carrierName,
        String trackingNo,
        Integer version) {
}
