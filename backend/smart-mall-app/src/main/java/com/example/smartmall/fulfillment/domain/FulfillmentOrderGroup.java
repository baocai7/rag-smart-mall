package com.example.smartmall.fulfillment.domain;

import java.time.Instant;
import java.util.List;

public record FulfillmentOrderGroup(
        long orderId,
        String orderNo,
        String status,
        Instant paidAt,
        Instant createdAt,
        int version,
        long warehouseId,
        String warehouseCode,
        String warehouseName,
        byte[] receiverCipher,
        byte[] phoneCipher,
        String provinceCode,
        String cityCode,
        String districtCode,
        byte[] detailCipher,
        List<Line> lines) {

    public FulfillmentOrderGroup {
        receiverCipher = receiverCipher.clone();
        phoneCipher = phoneCipher.clone();
        detailCipher = detailCipher.clone();
        lines = List.copyOf(lines);
    }

    @Override
    public byte[] receiverCipher() {
        return receiverCipher.clone();
    }

    @Override
    public byte[] phoneCipher() {
        return phoneCipher.clone();
    }

    @Override
    public byte[] detailCipher() {
        return detailCipher.clone();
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
