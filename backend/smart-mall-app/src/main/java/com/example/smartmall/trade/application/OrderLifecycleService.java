package com.example.smartmall.trade.application;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.example.smartmall.trade.domain.OrderLifecycleRepository;
import com.example.smartmall.trade.domain.OrderLifecycleRepository.InventoryBalance;
import com.example.smartmall.trade.domain.OrderLifecycleRepository.InventoryRelease;
import com.example.smartmall.trade.domain.OrderLifecycleRepository.LockedOrder;
import com.example.smartmall.trade.domain.OrderLifecycleRepository.ReservationAllocation;
import com.example.smartmall.trade.domain.OrderLifecycleRepository.StatusTransition;
import com.example.smartmall.trade.domain.OrderStateMachine;
import com.example.smartmall.trade.domain.OrderStatus;
import com.example.smartmall.trade.domain.TradeIdGenerator;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderLifecycleService {

    private static final String DEFAULT_CANCEL_REASON = "Cancelled by customer";
    private static final String TIMEOUT_CANCEL_REASON = "Payment timeout";

    private final OrderLifecycleRepository repository;
    private final TradeIdGenerator idGenerator;
    private final TraceIdGenerator traceIdGenerator;

    public OrderLifecycleService(
            OrderLifecycleRepository repository,
            TradeIdGenerator idGenerator,
            TraceIdGenerator traceIdGenerator) {
        this.repository = repository;
        this.idGenerator = idGenerator;
        this.traceIdGenerator = traceIdGenerator;
    }

    @Transactional
    public OrderActionResult cancelOwned(long userId, long orderId, String reason) {
        LockedOrder order = requireOwnedOrder(userId, orderId);
        OrderStatus current = orderStatus(order.status());
        if (current == OrderStatus.CANCELLED) {
            return result(order, true);
        }
        if (!OrderStateMachine.canTransition(current, OrderStatus.CANCELLED)
                || current != OrderStatus.PENDING_PAYMENT) {
            throw conflict("Only PENDING_PAYMENT orders can be cancelled.");
        }

        String normalizedReason = normalizeCancelReason(reason);
        String traceId = currentTraceId();
        releaseReservations(order, userId, normalizedReason, traceId);
        if (!repository.cancelOrder(order.id(), order.version(), normalizedReason)) {
            throw conflict("Order state changed before cancellation completed.");
        }
        repository.insertStatusTransition(new StatusTransition(
                idGenerator.nextId(),
                order.id(),
                current.name(),
                OrderStatus.CANCELLED.name(),
                userId,
                "USER",
                normalizedReason,
                traceId));
        return new OrderActionResult(
                order.id(),
                OrderStatus.CANCELLED.name(),
                order.version() + 1,
                normalizedReason,
                null,
                false);
    }

    @Transactional
    public OrderActionResult confirmOwned(long userId, long orderId) {
        LockedOrder order = requireOwnedOrder(userId, orderId);
        OrderStatus current = orderStatus(order.status());
        if (current == OrderStatus.COMPLETED) {
            return result(order, true);
        }
        if (!OrderStateMachine.canTransition(current, OrderStatus.COMPLETED)
                || current != OrderStatus.SHIPPED) {
            throw conflict("Only SHIPPED orders can be confirmed as received.");
        }

        Instant completedAt = Instant.now();
        String traceId = currentTraceId();
        if (!repository.completeOrder(order.id(), order.version(), completedAt)) {
            throw conflict("Order state changed before confirmation completed.");
        }
        repository.insertStatusTransition(new StatusTransition(
                idGenerator.nextId(),
                order.id(),
                current.name(),
                OrderStatus.COMPLETED.name(),
                userId,
                "USER",
                "Receipt confirmed by customer",
                traceId));
        return new OrderActionResult(
                order.id(),
                OrderStatus.COMPLETED.name(),
                order.version() + 1,
                order.cancelReason(),
                completedAt,
                false);
    }

    @Transactional
    public OrderActionResult startPickingByStaff(long actorUserId, long orderId) {
        LockedOrder order = repository.lockOrder(orderId)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.RESOURCE_NOT_FOUND, "Order was not found."));
        OrderStatus current = orderStatus(order.status());
        if (current == OrderStatus.PICKING) {
            return result(order, true);
        }
        if (current != OrderStatus.PAID
                || !OrderStateMachine.canTransition(current, OrderStatus.PICKING)) {
            throw conflict("Only PAID orders can enter picking.");
        }

        String traceId = currentTraceId();
        if (!repository.startPicking(order.id(), order.version())) {
            throw conflict("Order state changed before picking started.");
        }
        repository.insertStatusTransition(new StatusTransition(
                idGenerator.nextId(),
                order.id(),
                current.name(),
                OrderStatus.PICKING.name(),
                actorUserId,
                "STAFF",
                "Fulfillment group claimed for picking",
                traceId));
        return new OrderActionResult(
                order.id(),
                OrderStatus.PICKING.name(),
                order.version() + 1,
                order.cancelReason(),
                order.completedAt(),
                false);
    }

    @Transactional
    public OrderActionResult lockForShippingByStaff(long orderId) {
        LockedOrder order = repository.lockOrder(orderId)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.RESOURCE_NOT_FOUND, "Order was not found."));
        if (orderStatus(order.status()) != OrderStatus.PICKING) {
            throw conflict("Only PICKING orders can be shipped.");
        }
        return result(order, false);
    }

    @Transactional
    public OrderActionResult markShippedByStaff(
            long actorUserId, long orderId, int expectedVersion) {
        LockedOrder order = repository.lockOrder(orderId)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.RESOURCE_NOT_FOUND, "Order was not found."));
        OrderStatus current = orderStatus(order.status());
        if (current != OrderStatus.PICKING || order.version() != expectedVersion
                || !OrderStateMachine.canTransition(current, OrderStatus.SHIPPED)) {
            throw conflict("Order state changed before shipment completed.");
        }
        String traceId = currentTraceId();
        if (!repository.shipOrder(order.id(), expectedVersion)) {
            throw conflict("Order state changed before shipment completed.");
        }
        repository.insertStatusTransition(new StatusTransition(
                idGenerator.nextId(),
                order.id(),
                current.name(),
                OrderStatus.SHIPPED.name(),
                actorUserId,
                "STAFF",
                "All fulfillment groups shipped",
                traceId));
        return new OrderActionResult(
                order.id(),
                OrderStatus.SHIPPED.name(),
                expectedVersion + 1,
                order.cancelReason(),
                order.completedAt(),
                false);
    }

    @Transactional
    public boolean expirePending(long orderId, Instant cutoff) {
        LockedOrder order = repository.lockOrder(orderId).orElse(null);
        if (order == null
                || !OrderStatus.PENDING_PAYMENT.name().equals(order.status())
                || order.createdAt().isAfter(cutoff)) {
            return false;
        }

        String traceId = currentTraceId();
        releaseReservations(order, null, TIMEOUT_CANCEL_REASON, traceId);
        if (!repository.cancelOrder(order.id(), order.version(), TIMEOUT_CANCEL_REASON)) {
            throw new IllegalStateException("Expired order state changed while locked.");
        }
        repository.insertStatusTransition(new StatusTransition(
                idGenerator.nextId(),
                order.id(),
                OrderStatus.PENDING_PAYMENT.name(),
                OrderStatus.CANCELLED.name(),
                null,
                "SYSTEM",
                TIMEOUT_CANCEL_REASON,
                traceId));
        return true;
    }

    private void releaseReservations(
            LockedOrder order,
            Long actorUserId,
            String reason,
            String traceId) {
        List<ReservationAllocation> allocations = repository.findOutstandingReservations(order.id());
        for (ReservationAllocation allocation : allocations) {
            InventoryBalance inventory = repository.lockInventory(
                            allocation.warehouseId(), allocation.skuId())
                    .orElseThrow(() -> new IllegalStateException(
                            "Reserved inventory row is missing for order " + order.orderNo()));
            if (inventory.reservedQuantity() < allocation.quantity()) {
                throw new IllegalStateException(
                        "Reserved inventory is smaller than the order allocation for "
                                + order.orderNo());
            }
            repository.releaseInventory(inventory.inventoryId(), allocation.quantity());
            repository.insertInventoryRelease(new InventoryRelease(
                    idGenerator.nextId(),
                    inventory.warehouseId(),
                    inventory.skuId(),
                    order.id(),
                    releaseIdempotencyKey(order.id(), inventory.warehouseId(), inventory.skuId()),
                    allocation.quantity(),
                    inventory.onHandQuantity(),
                    inventory.reservedQuantity(),
                    "Release reservation for cancelled order " + order.orderNo() + ": " + reason,
                    actorUserId,
                    traceId));
        }
    }

    private LockedOrder requireOwnedOrder(long userId, long orderId) {
        return repository.lockOwnedOrder(userId, orderId)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.RESOURCE_NOT_FOUND, "Order was not found."));
    }

    private OrderActionResult result(LockedOrder order, boolean replayed) {
        return new OrderActionResult(
                order.id(),
                order.status(),
                order.version(),
                order.cancelReason(),
                order.completedAt(),
                replayed);
    }

    private OrderStatus orderStatus(String value) {
        try {
            return OrderStatus.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Stored order status is invalid: " + value, exception);
        }
    }

    private String currentTraceId() {
        return TraceContext.currentTraceId()
                .filter(value -> value.length() == 26)
                .orElseGet(traceIdGenerator::next);
    }

    private static String normalizeCancelReason(String value) {
        if (value == null || value.isBlank()) {
            return DEFAULT_CANCEL_REASON;
        }
        String normalized = value.trim();
        if (normalized.length() > 255) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    "reason must not exceed 255 characters.");
        }
        return normalized;
    }

    private static String releaseIdempotencyKey(long orderId, long warehouseId, long skuId) {
        return "REL:"
                + Long.toUnsignedString(orderId, 36) + ":"
                + Long.toUnsignedString(warehouseId, 36) + ":"
                + Long.toUnsignedString(skuId, 36);
    }

    private static ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
