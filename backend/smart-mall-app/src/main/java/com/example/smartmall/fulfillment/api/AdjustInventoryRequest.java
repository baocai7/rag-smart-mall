package com.example.smartmall.fulfillment.api;

public record AdjustInventoryRequest(
        Integer deltaOnHand,
        Integer version,
        String reason) {
}
