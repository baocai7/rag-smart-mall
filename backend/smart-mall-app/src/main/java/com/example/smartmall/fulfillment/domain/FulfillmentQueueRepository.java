package com.example.smartmall.fulfillment.domain;

public interface FulfillmentQueueRepository {

    FulfillmentQueuePage findQueue(
            WarehouseAccessScope scope, FulfillmentQueueQuery query);
}
