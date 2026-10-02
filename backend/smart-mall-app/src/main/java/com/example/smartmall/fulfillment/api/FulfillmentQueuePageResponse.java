package com.example.smartmall.fulfillment.api;

import com.example.smartmall.fulfillment.application.FulfillmentQueueView;
import java.util.List;

public record FulfillmentQueuePageResponse(
        List<Item> items,
        long total,
        int page,
        int size) {

    static FulfillmentQueuePageResponse from(FulfillmentQueueView view) {
        return new FulfillmentQueuePageResponse(
                view.items().stream().map(Item::from).toList(),
                view.total(),
                view.page(),
                view.size());
    }

    public record Item(
            String orderId,
            String orderNo,
            String status,
            String paidAt,
            String createdAt,
            int version,
            Warehouse warehouse,
            Recipient recipient,
            List<Line> lines) {

        private static Item from(FulfillmentQueueView.Item item) {
            return new Item(
                    Long.toUnsignedString(item.orderId()),
                    item.orderNo(),
                    item.status(),
                    item.paidAt().toString(),
                    item.createdAt().toString(),
                    item.version(),
                    new Warehouse(
                            Long.toUnsignedString(item.warehouse().id()),
                            item.warehouse().code(),
                            item.warehouse().name()),
                    new Recipient(
                            item.recipient().receiver(),
                            item.recipient().phone(),
                            item.recipient().provinceCode(),
                            item.recipient().cityCode(),
                            item.recipient().districtCode(),
                            item.recipient().detail()),
                    item.lines().stream().map(Line::from).toList());
        }
    }

    public record Warehouse(String id, String code, String name) {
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
            String orderItemId,
            String skuId,
            String skuCode,
            String title,
            String specJson,
            int orderedQuantity,
            int remainingQuantity) {

        private static Line from(FulfillmentQueueView.Line line) {
            return new Line(
                    Long.toUnsignedString(line.orderItemId()),
                    Long.toUnsignedString(line.skuId()),
                    line.skuCode(),
                    line.title(),
                    line.specJson(),
                    line.orderedQuantity(),
                    line.remainingQuantity());
        }
    }
}
