package com.example.smartmall.trade.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface AfterSaleRepository {

    boolean canCreateOwnAfterSale(long actorId);

    boolean canReadOwnOrder(long actorId);

    Optional<AfterSaleRecord> findById(long afterSaleId);

    Optional<AfterSaleRecord> findOwnedById(long userId, long afterSaleId);

    List<AfterSaleRecord> findByOrderId(long orderId);

    List<AfterSaleRecord> findOwnedList(long userId, int page, int size);

    List<AfterSaleRecord> findAdminList(AfterSaleStatus status, int page, int size);

    long countAdminList(AfterSaleStatus status);

    record OrderItemDetail(
            long id,
            long orderId,
            long productId,
            long skuId,
            String titleSnapshot,
            BigDecimal unitPrice,
            int quantity,
            int afterSaleQty,
            BigDecimal lineAmount
    ) {}

    List<OrderItemDetail> findOrderItems(long orderId);

    void insertAfterSale(
            long id,
            String afterSaleNo,
            long orderId,
            long userId,
            AfterSaleType type,
            AfterSaleStatus status,
            String reason,
            String description,
            BigDecimal requestedAmount,
            int version
    );

    void insertItem(long afterSaleId, long orderItemId, int quantity, BigDecimal amount);

    void insertAttachment(long id, long afterSaleId, long fileId, int sortOrder);

    void insertEvent(
            long id,
            long afterSaleId,
            AfterSaleStatus fromStatus,
            AfterSaleStatus toStatus,
            Long actorUserId,
            String note,
            String traceId
    );

    void updateOrderItemAfterSaleQty(long orderItemId, int additionalQty);

    void revertOrderItemAfterSaleQty(long orderItemId, int quantityToRevert);

    void updateOrderStatus(long orderId, OrderStatus status);

    boolean updateReview(
            long afterSaleId,
            AfterSaleStatus status,
            BigDecimal approvedAmount,
            long reviewerId,
            String resultText,
            int expectedVersion
    );

    boolean updateStatus(
            long afterSaleId,
            AfterSaleStatus status,
            int expectedVersion
    );

    void replenishInventory(
            long logId,
            long warehouseId,
            long skuId,
            int quantity,
            long afterSaleId,
            long orderItemId,
            long orderId,
            long actorId,
            String afterSaleNo,
            String traceId
    );
}
