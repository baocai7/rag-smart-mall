package com.example.smartmall.trade.application;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.example.smartmall.trade.domain.AfterSaleRecord;
import com.example.smartmall.trade.domain.AfterSaleRepository;
import com.example.smartmall.trade.domain.AfterSaleRepository.OrderItemDetail;
import com.example.smartmall.trade.domain.AfterSaleStatus;
import com.example.smartmall.trade.domain.AfterSaleType;
import com.example.smartmall.trade.domain.OrderStatus;
import com.example.smartmall.trade.domain.OrderStateMachine;
import com.example.smartmall.trade.domain.PlacedOrder;
import com.example.smartmall.trade.domain.TradeIdGenerator;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AfterSaleService {

    private static final Duration AFTER_SALE_WINDOW = Duration.ofDays(7);
    private static final int MAX_ATTACHMENTS = 5;

    private final AfterSaleRepository afterSaleRepository;
    private final OrderReadService orderReadService;
    private final TradeIdGenerator idGenerator;
    private final TraceIdGenerator traceIdGenerator;
    private final TransactionTemplate transactionTemplate;

    public AfterSaleService(
            AfterSaleRepository afterSaleRepository,
            OrderReadService orderReadService,
            TradeIdGenerator idGenerator,
            TraceIdGenerator traceIdGenerator,
            PlatformTransactionManager transactionManager) {
        this.afterSaleRepository = afterSaleRepository;
        this.orderReadService = orderReadService;
        this.idGenerator = idGenerator;
        this.traceIdGenerator = traceIdGenerator;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.transactionTemplate.setTimeout(10);
    }

    public record ApplyItemCommand(long orderItemId, int quantity) {}

    public record ApplyAfterSaleCommand(
            long orderId,
            AfterSaleType type,
            String reason,
            String description,
            List<ApplyItemCommand> items,
            List<Long> fileIds
    ) {}

    public AfterSaleRecord apply(long userId, ApplyAfterSaleCommand command) {
        if (!afterSaleRepository.canCreateOwnAfterSale(userId)) {
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Access denied: missing after-sale create authority.");
        }

        Objects.requireNonNull(command, "command must not be null");
        if (command.type() == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "After-sale type is required.");
        }
        if (command.reason() == null || command.reason().isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "After-sale reason is required.");
        }
        if (command.reason().length() > 255) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "After-sale reason cannot exceed 255 characters.");
        }
        if (command.description() != null && command.description().length() > 2000) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Description cannot exceed 2000 characters.");
        }
        if (command.items() == null || command.items().isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "At least one order item must be specified.");
        }
        if (command.fileIds() != null && command.fileIds().size() > MAX_ATTACHMENTS) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "At most " + MAX_ATTACHMENTS + " attachments allowed.");
        }

        PlacedOrder order = orderReadService.getOwned(userId, command.orderId());
        OrderStatus currentStatus = OrderStatus.fromCode(order.status());

        if (currentStatus == OrderStatus.PENDING_PAYMENT || currentStatus == OrderStatus.CANCELLED) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "Order in " + currentStatus + " state cannot apply for after-sale.");
        }

        if (currentStatus == OrderStatus.COMPLETED) {
            Instant cutoff = order.updatedAt().plus(AFTER_SALE_WINDOW);
            if (Instant.now().isAfter(cutoff)) {
                throw new ApiException(ErrorCode.STATE_CONFLICT, "After-sale window expired for completed order.");
            }
        }

        List<OrderItemDetail> dbItems = afterSaleRepository.findOrderItems(order.id());
        Map<Long, OrderItemDetail> itemMap = dbItems.stream()
                .collect(Collectors.toMap(OrderItemDetail::id, it -> it));

        BigDecimal totalRefundAmount = BigDecimal.ZERO;
        for (ApplyItemCommand cmdItem : command.items()) {
            OrderItemDetail dbItem = itemMap.get(cmdItem.orderItemId());
            if (dbItem == null) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "Order item " + cmdItem.orderItemId() + " does not belong to order.");
            }
            int remainingQty = dbItem.quantity() - dbItem.afterSaleQty();
            if (cmdItem.quantity() <= 0 || cmdItem.quantity() > remainingQty) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED,
                        "Quantity " + cmdItem.quantity() + " invalid for item " + cmdItem.orderItemId() + ". Remaining: " + remainingQty);
            }
            BigDecimal lineAmount = dbItem.unitPrice().multiply(BigDecimal.valueOf(cmdItem.quantity()));
            totalRefundAmount = totalRefundAmount.add(lineAmount);
        }

        long afterSaleId = idGenerator.nextId();
        String afterSaleNo = "AS" + Long.toUnsignedString(afterSaleId);
        String traceId = TraceContext.currentTraceId().orElseGet(traceIdGenerator::next);
        final BigDecimal finalRefundAmount = totalRefundAmount;

        return transactionTemplate.execute(status -> {
            afterSaleRepository.insertAfterSale(
                    afterSaleId,
                    afterSaleNo,
                    order.id(),
                    userId,
                    command.type(),
                    AfterSaleStatus.SUBMITTED,
                    command.reason().trim(),
                    command.description() == null ? null : command.description().trim(),
                    finalRefundAmount,
                    0
            );

            for (ApplyItemCommand cmdItem : command.items()) {
                OrderItemDetail dbItem = itemMap.get(cmdItem.orderItemId());
                BigDecimal lineAmount = dbItem.unitPrice().multiply(BigDecimal.valueOf(cmdItem.quantity()));
                afterSaleRepository.insertItem(afterSaleId, cmdItem.orderItemId(), cmdItem.quantity(), lineAmount);
                afterSaleRepository.updateOrderItemAfterSaleQty(cmdItem.orderItemId(), cmdItem.quantity());
            }

            if (command.fileIds() != null) {
                int sort = 0;
                for (Long fileId : command.fileIds()) {
                    if (fileId != null && fileId > 0) {
                        afterSaleRepository.insertAttachment(idGenerator.nextId(), afterSaleId, fileId, sort++);
                    }
                }
            }

            afterSaleRepository.insertEvent(
                    idGenerator.nextId(),
                    afterSaleId,
                    null,
                    AfterSaleStatus.SUBMITTED,
                    userId,
                    "Customer submitted after-sale request.",
                    traceId
            );

            if (OrderStateMachine.canTransition(currentStatus, OrderStatus.AFTER_SALE)) {
                afterSaleRepository.updateOrderStatus(order.id(), OrderStatus.AFTER_SALE);
            }

            if (!afterSaleRepository.canCreateOwnAfterSale(userId)) {
                status.setRollbackOnly();
                throw new ApiException(ErrorCode.ACCESS_DENIED, "Access revoked during transaction commit.");
            }

            return afterSaleRepository.findById(afterSaleId)
                    .orElseThrow(() -> new IllegalStateException("Failed to load newly created after-sale."));
        });
    }

    public AfterSaleRecord getOwned(long userId, long afterSaleId) {
        if (!afterSaleRepository.canReadOwnOrder(userId)) {
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Access denied: missing order read authority.");
        }
        return afterSaleRepository.findOwnedById(userId, afterSaleId)
                .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "After-sale request not found."));
    }

    public AfterSaleRecord getById(long afterSaleId) {
        return afterSaleRepository.findById(afterSaleId)
                .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "After-sale request not found."));
    }

    public List<AfterSaleRecord> listByOrder(long userId, long orderId) {
        orderReadService.getOwned(userId, orderId);
        return afterSaleRepository.findByOrderId(orderId);
    }

    public List<AfterSaleRecord> listOwned(long userId, int page, int size) {
        if (!afterSaleRepository.canReadOwnOrder(userId)) {
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Access denied: missing order read authority.");
        }
        return afterSaleRepository.findOwnedList(userId, page, size);
    }

    public record ReviewAfterSaleCommand(String action, BigDecimal approvedAmount, String resultText) {}

    public AfterSaleRecord review(long reviewerId, long afterSaleId, ReviewAfterSaleCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        if (command.action() == null || command.action().isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Review action is required (APPROVE or REJECT).");
        }
        String action = command.action().trim().toUpperCase();
        if (!"APPROVE".equals(action) && !"REJECT".equals(action)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Review action must be APPROVE or REJECT.");
        }

        String traceId = TraceContext.currentTraceId().orElseGet(traceIdGenerator::next);

        return transactionTemplate.execute(status -> {
            AfterSaleRecord existing = afterSaleRepository.findById(afterSaleId)
                    .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "After-sale request not found."));

            if (existing.status() != AfterSaleStatus.SUBMITTED && existing.status() != AfterSaleStatus.REVIEWING) {
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "After-sale request in " + existing.status() + " cannot be reviewed.");
            }

            AfterSaleStatus nextStatus;
            BigDecimal approvedAmount;
            if ("REJECT".equals(action)) {
                nextStatus = AfterSaleStatus.REJECTED;
                approvedAmount = BigDecimal.ZERO;
                for (AfterSaleRecord.AfterSaleItemRecord item : existing.items()) {
                    afterSaleRepository.revertOrderItemAfterSaleQty(item.orderItemId(), item.quantity());
                }
            } else {
                approvedAmount = command.approvedAmount() != null
                        ? command.approvedAmount()
                        : existing.requestedAmount();
                if (existing.type() == AfterSaleType.REFUND_ONLY) {
                    nextStatus = AfterSaleStatus.COMPLETED;
                } else {
                    nextStatus = AfterSaleStatus.APPROVED;
                }
            }

            boolean updated = afterSaleRepository.updateReview(
                    afterSaleId, nextStatus, approvedAmount, reviewerId,
                    command.resultText() == null ? null : command.resultText().trim(),
                    existing.version()
            );
            if (!updated) {
                throw new ApiException(ErrorCode.STATE_CONFLICT, "Concurrent modification on after-sale request.");
            }

            afterSaleRepository.insertEvent(
                    idGenerator.nextId(),
                    afterSaleId,
                    existing.status(),
                    nextStatus,
                    reviewerId,
                    "Review result: " + action + (command.resultText() != null ? " - " + command.resultText().trim() : ""),
                    traceId
            );

            return afterSaleRepository.findById(afterSaleId)
                    .orElseThrow(() -> new IllegalStateException("Failed to load reviewed after-sale."));
        });
    }

    public AfterSaleRecord receiveReturn(long actorId, long afterSaleId, long warehouseId) {
        String traceId = TraceContext.currentTraceId().orElseGet(traceIdGenerator::next);

        return transactionTemplate.execute(status -> {
            AfterSaleRecord existing = afterSaleRepository.findById(afterSaleId)
                    .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "After-sale request not found."));

            if (existing.type() != AfterSaleType.RETURN_REFUND) {
                throw new ApiException(ErrorCode.STATE_CONFLICT, "Only RETURN_REFUND after-sales can be received in warehouse.");
            }
            if (existing.status() != AfterSaleStatus.APPROVED && existing.status() != AfterSaleStatus.RETURNING) {
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "After-sale request in " + existing.status() + " cannot be received.");
            }

            List<OrderItemDetail> orderItems = afterSaleRepository.findOrderItems(existing.orderId());
            Map<Long, OrderItemDetail> orderItemMap = orderItems.stream()
                    .collect(Collectors.toMap(OrderItemDetail::id, it -> it));

            for (AfterSaleRecord.AfterSaleItemRecord asItem : existing.items()) {
                OrderItemDetail oi = orderItemMap.get(asItem.orderItemId());
                if (oi != null) {
                    afterSaleRepository.replenishInventory(
                            idGenerator.nextId(),
                            warehouseId,
                            oi.skuId(),
                            asItem.quantity(),
                            afterSaleId,
                            asItem.orderItemId(),
                            existing.orderId(),
                            actorId,
                            existing.afterSaleNo(),
                            traceId
                    );
                }
            }

            AfterSaleStatus nextStatus = AfterSaleStatus.COMPLETED;
            boolean updated = afterSaleRepository.updateStatus(afterSaleId, nextStatus, existing.version());
            if (!updated) {
                throw new ApiException(ErrorCode.STATE_CONFLICT, "Concurrent modification on after-sale request.");
            }

            afterSaleRepository.insertEvent(
                    idGenerator.nextId(),
                    afterSaleId,
                    existing.status(),
                    nextStatus,
                    actorId,
                    "Warehouse " + warehouseId + " confirmed return receipt. Inventory replenished (RETURN_IN).",
                    traceId
            );

            return afterSaleRepository.findById(afterSaleId)
                    .orElseThrow(() -> new IllegalStateException("Failed to load after-sale after receiving."));
        });
    }

    public List<AfterSaleRecord> listAdmin(AfterSaleStatus status, int page, int size) {
        return afterSaleRepository.findAdminList(status, page, size);
    }

    public long countAdmin(AfterSaleStatus status) {
        return afterSaleRepository.countAdminList(status);
    }
}
