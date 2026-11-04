package com.example.smartmall.trade.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface OrderRepository {

    Optional<PlacedOrder> findByUserAndIdempotencyKey(long userId, String idempotencyKey);

    OrderPage findOwnedPage(long userId, OrderStatus status, int page, int size);

    Optional<PlacedOrder> findOwnedById(long userId, long orderId);

    boolean canCreateOwnOrder(long actorId);

    boolean canReadOwnOrder(long actorId);

    boolean lockActiveUser(long userId);

    Optional<CheckoutAddressRevision> lockOwnedAddress(long userId, long addressId);

    List<SkuSellableFacts> findSkuSellableFacts(List<Long> skuIds);

    List<InventoryRow> lockInventoryRows(List<Long> skuIds);

    void reserveInventory(long inventoryId, int deltaReserved);

    void insertInventoryLog(InventoryReserveLog log);

    void insertOrder(NewOrder order);

    void insertOrderItem(NewOrderItem item);

    void insertOrderAddress(NewOrderAddress address);

    void insertStatusLog(NewOrderStatusLog statusLog);

    void insertOrderCreatedEvent(OrderCreatedEvent event);

    void deleteSelectedCartLines(long userId, List<Long> skuIds);

    record SkuSellableFacts(
            long productId,
            long skuId,
            String productNo,
            String skuCode,
            String title,
            String specJson,
            String imageObjectKey,
            Long coverFileId,
            BigDecimal salePrice,
            boolean productOnSale,
            boolean skuEnabled,
            long availableQuantity) {
    }

    record InventoryRow(
            long inventoryId,
            long warehouseId,
            long skuId,
            int onHandQty,
            int reservedQty,
            int availableQty) {
    }

    record InventoryReserveLog(
            long id,
            long warehouseId,
            long skuId,
            long orderId,
            String idempotencyKey,
            int deltaReserved,
            int beforeOnHand,
            int afterOnHand,
            int beforeReserved,
            int afterReserved,
            String reason,
            Long actorUserId,
            String traceId) {
    }

    record NewOrder(
            long id,
            String orderNo,
            long userId,
            BigDecimal subtotal,
            BigDecimal shippingFee,
            BigDecimal payableAmount,
            String idempotencyKey,
            byte[] requestHash,
            byte[] previewTokenHash,
            String remark) {
    }

    record NewOrderItem(
            long id,
            long orderId,
            long productId,
            long skuId,
            String productNoSnapshot,
            String skuCodeSnapshot,
            String titleSnapshot,
            String specSnapshotJson,
            String imageObjectKeySnapshot,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal lineAmount) {
    }

    record NewOrderAddress(
            long id,
            long orderId,
            byte[] receiverCipher,
            byte[] phoneCipher,
            byte[] phoneHash,
            String provinceCode,
            String cityCode,
            String districtCode,
            byte[] detailCipher,
            byte[] snapshotHash) {
    }

    record NewOrderStatusLog(
            long id,
            long orderId,
            String toStatus,
            Long actorUserId,
            String actorType,
            String reason,
            String traceId) {
    }

    record OrderCreatedEvent(
            long id,
            String eventId,
            long orderId,
            String payloadJson) {
    }
}
