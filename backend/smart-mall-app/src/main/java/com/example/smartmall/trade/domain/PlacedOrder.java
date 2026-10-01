package com.example.smartmall.trade.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public record PlacedOrder(
        long id,
        String orderNo,
        long userId,
        String status,
        Instant createdAt,
        Instant updatedAt,
        String remark,
        BigDecimal goodsAmount,
        BigDecimal freightAmount,
        BigDecimal payAmount,
        String idempotencyKey,
        byte[] requestHash,
        OrderAddressCiphers addressCiphers,
        List<Item> items,
        List<StatusEvent> timeline) {

    public PlacedOrder {
        requestHash = requestHash.clone();
        items = List.copyOf(items);
        timeline = List.copyOf(timeline);
    }

    @Override
    public byte[] requestHash() {
        return requestHash.clone();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PlacedOrder that)) {
            return false;
        }
        return id == that.id
                && userId == that.userId
                && orderNo.equals(that.orderNo)
                && status.equals(that.status)
                && createdAt.equals(that.createdAt)
                && updatedAt.equals(that.updatedAt)
                && Objects.equals(remark, that.remark)
                && goodsAmount.equals(that.goodsAmount)
                && freightAmount.equals(that.freightAmount)
                && payAmount.equals(that.payAmount)
                && idempotencyKey.equals(that.idempotencyKey)
                && Arrays.equals(requestHash, that.requestHash)
                && addressCiphers.equals(that.addressCiphers)
                && items.equals(that.items)
                && timeline.equals(that.timeline);
    }

    @Override
    public int hashCode() {
        int result = Long.hashCode(id);
        result = 31 * result + orderNo.hashCode();
        result = 31 * result + Long.hashCode(userId);
        result = 31 * result + status.hashCode();
        result = 31 * result + createdAt.hashCode();
        result = 31 * result + updatedAt.hashCode();
        result = 31 * result + Objects.hashCode(remark);
        result = 31 * result + goodsAmount.hashCode();
        result = 31 * result + freightAmount.hashCode();
        result = 31 * result + payAmount.hashCode();
        result = 31 * result + idempotencyKey.hashCode();
        result = 31 * result + Arrays.hashCode(requestHash);
        result = 31 * result + addressCiphers.hashCode();
        result = 31 * result + items.hashCode();
        result = 31 * result + timeline.hashCode();
        return result;
    }

    public record Item(
            long productId,
            long skuId,
            String title,
            String cover,
            String specsText,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal amount) {
    }

    public record StatusEvent(
            String status,
            String label,
            Instant at,
            String actor) {
    }
}
