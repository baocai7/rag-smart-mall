package com.example.smartmall.trade.api;

import com.example.smartmall.auth.application.UserAddressService.OwnedAddressPlaintext;
import com.example.smartmall.fulfillment.application.ShipmentTimelineView;
import com.example.smartmall.trade.domain.PlacedOrder;
import java.util.List;

public record OrderResponse(
        String id,
        String orderNo,
        String userId,
        String status,
        String createdAt,
        String updatedAt,
        String remark,
        String goodsAmount,
        String freightAmount,
        String payAmount,
        AddressSnapshot addressSnapshot,
        List<Item> items,
        List<TimelineEvent> timeline,
        Shipment shipment,
        String idempotencyKey) {

    static OrderResponse from(
            PlacedOrder order,
            OwnedAddressPlaintext address,
            ShipmentTimelineView shipmentTimeline) {
        return new OrderResponse(
                Long.toUnsignedString(order.id()),
                order.orderNo(),
                Long.toUnsignedString(order.userId()),
                order.status(),
                order.createdAt().toString(),
                order.updatedAt().toString(),
                order.remark() == null ? "" : order.remark(),
                order.goodsAmount().toPlainString(),
                order.freightAmount().toPlainString(),
                order.payAmount().toPlainString(),
                new AddressSnapshot(
                        address.receiver(),
                        address.phone(),
                        address.province(),
                        address.city(),
                        address.district(),
                address.detail()),
                order.items().stream().map(Item::from).toList(),
                order.timeline().stream().map(TimelineEvent::from).toList(),
                Shipment.from(shipmentTimeline),
                order.idempotencyKey());
    }

    public record AddressSnapshot(
            String receiver,
            String phone,
            String province,
            String city,
            String district,
            String detail) {
    }

    public record Item(
            String productId,
            String skuId,
            String title,
            String cover,
            String specsText,
            String unitPrice,
            int quantity,
            String amount) {

        static Item from(PlacedOrder.Item item) {
            return new Item(
                    Long.toUnsignedString(item.productId()),
                    Long.toUnsignedString(item.skuId()),
                    item.title(),
                    item.cover(),
                    item.specsText(),
                    item.unitPrice().toPlainString(),
                    item.quantity(),
                    item.amount().toPlainString());
        }
    }

    public record TimelineEvent(
            String status,
            String label,
            String at,
            String actor) {

        private static TimelineEvent from(PlacedOrder.StatusEvent event) {
            return new TimelineEvent(
                    event.status(),
                    event.label(),
                    event.at().toString(),
                    event.actor());
        }
    }

    public record Shipment(
            String company,
            String trackingNo,
            List<TimelineEvent> events) {

        private static Shipment from(ShipmentTimelineView view) {
            if (view == null) {
                return null;
            }
            return new Shipment(
                    view.company(),
                    view.trackingNo(),
                    view.events().stream()
                            .map(event -> new TimelineEvent(
                                    event.status(),
                                    event.label(),
                                    event.at().toString(),
                                    event.source()))
                            .toList());
        }
    }
}
