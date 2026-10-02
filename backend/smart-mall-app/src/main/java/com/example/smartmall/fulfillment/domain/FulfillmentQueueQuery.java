package com.example.smartmall.fulfillment.domain;

import java.time.Instant;

public record FulfillmentQueueQuery(
        Long warehouseId,
        String status,
        Instant paidFrom,
        Instant paidTo,
        int page,
        int size) {
}
