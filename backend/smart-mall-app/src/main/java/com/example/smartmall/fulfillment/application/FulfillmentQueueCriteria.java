package com.example.smartmall.fulfillment.application;

public record FulfillmentQueueCriteria(
        String warehouseId,
        String status,
        String paidFrom,
        String paidTo,
        String page,
        String size) {
}
