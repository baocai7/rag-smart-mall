package com.example.smartmall.fulfillment.application;

import java.time.Instant;
import java.util.List;

public record FulfillmentQueueView(
        List<Item> items,
        long total,
        int page,
        int size) {

    public record Item(
            long orderId,
            String orderNo,
            String status,
            Instant paidAt,
            Instant createdAt,
            int version,
            Warehouse warehouse,
            Recipient recipient,
            List<Line> lines) {
    }

    public record Warehouse(long id, String code, String name) {
    }

    public record Recipient(
            String receiver,
            String phone,
            String provinceCode,
            String cityCode,
            String districtCode,
            String detail) {
    }

    public record Line(
            long orderItemId,
            long skuId,
            String skuCode,
            String title,
            String specJson,
            int orderedQuantity,
            int remainingQuantity) {
    }
}
