package com.example.smartmall.fulfillment.domain;

import java.util.List;

public record FulfillmentQueuePage(
        List<FulfillmentOrderGroup> items,
        long total,
        int page,
        int size) {

    public FulfillmentQueuePage {
        items = List.copyOf(items);
    }
}
