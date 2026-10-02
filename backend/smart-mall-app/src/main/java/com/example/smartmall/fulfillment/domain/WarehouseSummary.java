package com.example.smartmall.fulfillment.domain;

public record WarehouseSummary(
        long id,
        String code,
        String name,
        String regionCode,
        String status) {
}
