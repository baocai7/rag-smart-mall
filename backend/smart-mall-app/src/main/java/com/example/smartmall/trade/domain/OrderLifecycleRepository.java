package com.example.smartmall.trade.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OrderLifecycleRepository {

    boolean canCancelOwnOrder(long actorId);

    boolean canConfirmOwnOrder(long actorId);

    Optional<LockedOrder> lockOwnedOrder(long userId, long orderId);

    Optional<LockedOrder> lockOrder(long orderId);

    List<Long> findExpiredPendingOrderIds(Instant cutoff, int batchSize);

    List<ReservationAllocation> findOutstandingReservations(long orderId);

    Optional<InventoryBalance> lockInventory(long warehouseId, long skuId);

    void releaseInventory(long inventoryId, int quantity);

    void insertInventoryRelease(InventoryRelease release);

    boolean cancelOrder(long orderId, int expectedVersion, String reason);

    boolean completeOrder(long orderId, int expectedVersion, Instant completedAt);

    boolean startPicking(long orderId, int expectedVersion);

    boolean shipOrder(long orderId, int expectedVersion);

    void insertStatusTransition(StatusTransition transition);

    record LockedOrder(
            long id,
            String orderNo,
            String status,
            int version,
            String cancelReason,
            Instant completedAt,
            Instant createdAt) {
    }

    record ReservationAllocation(
            long warehouseId,
            long skuId,
            int quantity) {
    }

    record InventoryBalance(
            long inventoryId,
            long warehouseId,
            long skuId,
            int onHandQuantity,
            int reservedQuantity) {
    }

    record InventoryRelease(
            long id,
            long warehouseId,
            long skuId,
            long orderId,
            String idempotencyKey,
            int quantity,
            int onHandQuantity,
            int beforeReservedQuantity,
            String reason,
            Long actorUserId,
            String traceId) {
    }

    record StatusTransition(
            long id,
            long orderId,
            String fromStatus,
            String toStatus,
            Long actorUserId,
            String actorType,
            String reason,
            String traceId) {
    }
}
