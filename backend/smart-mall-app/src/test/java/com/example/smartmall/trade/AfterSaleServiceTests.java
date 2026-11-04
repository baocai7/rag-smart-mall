package com.example.smartmall.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.example.smartmall.trade.application.AfterSaleService;
import com.example.smartmall.trade.application.AfterSaleService.ApplyAfterSaleCommand;
import com.example.smartmall.trade.application.AfterSaleService.ApplyItemCommand;
import com.example.smartmall.trade.application.OrderReadService;
import com.example.smartmall.trade.domain.AfterSaleRecord;
import com.example.smartmall.trade.domain.AfterSaleRepository;
import com.example.smartmall.trade.domain.AfterSaleRepository.OrderItemDetail;
import com.example.smartmall.trade.domain.AfterSaleStatus;
import com.example.smartmall.trade.domain.AfterSaleType;
import com.example.smartmall.trade.domain.OrderAddressCiphers;
import com.example.smartmall.trade.domain.OrderStatus;
import com.example.smartmall.trade.domain.PlacedOrder;
import com.example.smartmall.trade.domain.TradeIdGenerator;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

class AfterSaleServiceTests {

    private final AfterSaleRepository repository = mock(AfterSaleRepository.class);
    private final OrderReadService orderReadService = mock(OrderReadService.class);
    private final TradeIdGenerator ids = mock(TradeIdGenerator.class);
    private final TraceIdGenerator traces = mock(TraceIdGenerator.class);
    private final PlatformTransactionManager transactionManager = new PlatformTransactionManager() {
        @Override
        public TransactionStatus getTransaction(TransactionDefinition definition) {
            return mock(TransactionStatus.class);
        }

        @Override
        public void commit(TransactionStatus status) {
        }

        @Override
        public void rollback(TransactionStatus status) {
        }
    };

    private final AfterSaleService service = new AfterSaleService(
            repository, orderReadService, ids, traces, transactionManager);

    private final long userId = 1001L;
    private final long orderId = 2001L;
    private final long orderItemId = 3001L;

    private PlacedOrder sampleOrder(String status) {
        byte[] b = new byte[8];
        return new PlacedOrder(
                orderId,
                "ORD-2001",
                userId,
                status,
                Instant.now(),
                Instant.now(),
                "test",
                BigDecimal.valueOf(100),
                BigDecimal.ZERO,
                BigDecimal.valueOf(100),
                "idempotency-1",
                new byte[32],
                new OrderAddressCiphers(b, b, b, "11", "1101", "110101", b, b),
                List.of(new PlacedOrder.Item(101L, 1001L, "Test Product", "cover", "spec", BigDecimal.valueOf(50), 2, BigDecimal.valueOf(100))),
                List.of()
        );
    }

    @BeforeEach
    void setup() {
        when(repository.canCreateOwnAfterSale(userId)).thenReturn(true);
        when(repository.canReadOwnOrder(userId)).thenReturn(true);
        when(orderReadService.getOwned(userId, orderId)).thenReturn(sampleOrder("SHIPPED"));
        when(ids.nextId()).thenReturn(9001L, 9002L, 9003L);
        when(traces.next()).thenReturn("01M6DENCPWGNF0W56DXSTXSGG1");
        when(repository.findOrderItems(orderId)).thenReturn(List.of(
                new OrderItemDetail(orderItemId, orderId, 101L, 1001L, "Test Product", BigDecimal.valueOf(50), 2, 0, BigDecimal.valueOf(100))
        ));
    }

    @Test
    void apply_success() {
        AfterSaleRecord savedRecord = new AfterSaleRecord(
                9001L,
                "AS9001",
                orderId,
                userId,
                AfterSaleType.REFUND_ONLY,
                AfterSaleStatus.SUBMITTED,
                "Damaged product",
                "Screen was broken",
                BigDecimal.valueOf(50),
                null,
                null,
                null,
                null,
                0,
                Instant.now(),
                Instant.now(),
                List.of(),
                List.of(),
                List.of()
        );
        when(repository.findById(9001L)).thenReturn(Optional.of(savedRecord));

        ApplyAfterSaleCommand cmd = new ApplyAfterSaleCommand(
                orderId,
                AfterSaleType.REFUND_ONLY,
                "Damaged product",
                "Screen was broken",
                List.of(new ApplyItemCommand(orderItemId, 1)),
                List.of(888L)
        );

        AfterSaleRecord result = service.apply(userId, cmd);

        assertThat(result).isNotNull();
        assertThat(result.afterSaleNo()).isEqualTo("AS9001");
        verify(repository).insertAfterSale(
                9001L, "AS9001", orderId, userId, AfterSaleType.REFUND_ONLY,
                AfterSaleStatus.SUBMITTED, "Damaged product", "Screen was broken",
                BigDecimal.valueOf(50), 0);
        verify(repository).insertItem(9001L, orderItemId, 1, BigDecimal.valueOf(50));
        verify(repository).updateOrderItemAfterSaleQty(orderItemId, 1);
        verify(repository).updateOrderStatus(orderId, OrderStatus.AFTER_SALE);
    }

    @Test
    void apply_missingAuthority_forbidden() {
        when(repository.canCreateOwnAfterSale(userId)).thenReturn(false);

        ApplyAfterSaleCommand cmd = new ApplyAfterSaleCommand(
                orderId,
                AfterSaleType.REFUND_ONLY,
                "Reason",
                null,
                List.of(new ApplyItemCommand(orderItemId, 1)),
                null
        );

        assertThatThrownBy(() -> service.apply(userId, cmd))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).errorCode())
                .isEqualTo(ErrorCode.ACCESS_DENIED);
    }

    @Test
    void apply_pendingPaymentOrder_invalidState() {
        when(orderReadService.getOwned(userId, orderId)).thenReturn(sampleOrder("PENDING_PAYMENT"));

        ApplyAfterSaleCommand cmd = new ApplyAfterSaleCommand(
                orderId,
                AfterSaleType.REFUND_ONLY,
                "Reason",
                null,
                List.of(new ApplyItemCommand(orderItemId, 1)),
                null
        );

        assertThatThrownBy(() -> service.apply(userId, cmd))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).errorCode())
                .isEqualTo(ErrorCode.STATE_CONFLICT);
    }

    @Test
    void apply_quantityExceeded_validationFailed() {
        ApplyAfterSaleCommand cmd = new ApplyAfterSaleCommand(
                orderId,
                AfterSaleType.REFUND_ONLY,
                "Reason",
                null,
                List.of(new ApplyItemCommand(orderItemId, 3)), // only 2 available
                null
        );

        assertThatThrownBy(() -> service.apply(userId, cmd))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).errorCode())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void getOwned_success() {
        AfterSaleRecord record = new AfterSaleRecord(
                9001L, "AS9001", orderId, userId, AfterSaleType.REFUND_ONLY,
                AfterSaleStatus.SUBMITTED, "Reason", null, BigDecimal.valueOf(50),
                null, null, null, null, 0, Instant.now(), Instant.now(),
                List.of(), List.of(), List.of()
        );
        when(repository.findOwnedById(userId, 9001L)).thenReturn(Optional.of(record));

        AfterSaleRecord result = service.getOwned(userId, 9001L);
        assertThat(result).isNotNull();
        assertThat(result.id()).isEqualTo(9001L);
    }

    @Test
    void getOwned_notFound() {
        when(repository.findOwnedById(userId, 9001L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getOwned(userId, 9001L))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).errorCode())
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    void review_approve_refundOnly_completed() {
        AfterSaleRecord record = new AfterSaleRecord(
                9001L, "AS9001", orderId, userId, AfterSaleType.REFUND_ONLY,
                AfterSaleStatus.SUBMITTED, "Reason", null, BigDecimal.valueOf(50),
                null, null, null, null, 0, Instant.now(), Instant.now(),
                List.of(), List.of(), List.of()
        );
        when(repository.findById(9001L)).thenReturn(Optional.of(record));
        when(repository.updateReview(anyLong(), any(), any(), anyLong(), any(), anyInt())).thenReturn(true);

        AfterSaleService.ReviewAfterSaleCommand cmd = new AfterSaleService.ReviewAfterSaleCommand(
                "APPROVE", BigDecimal.valueOf(50), "Looks good");
        service.review(88L, 9001L, cmd);

        verify(repository).updateReview(9001L, AfterSaleStatus.COMPLETED, BigDecimal.valueOf(50), 88L, "Looks good", 0);
    }

    @Test
    void review_reject_revertsQty() {
        AfterSaleRecord.AfterSaleItemRecord item = new AfterSaleRecord.AfterSaleItemRecord(9001L, orderItemId, 2, BigDecimal.valueOf(100));
        AfterSaleRecord record = new AfterSaleRecord(
                9001L, "AS9001", orderId, userId, AfterSaleType.REFUND_ONLY,
                AfterSaleStatus.SUBMITTED, "Reason", null, BigDecimal.valueOf(100),
                null, null, null, null, 0, Instant.now(), Instant.now(),
                List.of(item), List.of(), List.of()
        );
        when(repository.findById(9001L)).thenReturn(Optional.of(record));
        when(repository.updateReview(anyLong(), any(), any(), anyLong(), any(), anyInt())).thenReturn(true);

        AfterSaleService.ReviewAfterSaleCommand cmd = new AfterSaleService.ReviewAfterSaleCommand(
                "REJECT", null, "Not damaged");
        service.review(88L, 9001L, cmd);

        verify(repository).revertOrderItemAfterSaleQty(orderItemId, 2);
        verify(repository).updateReview(9001L, AfterSaleStatus.REJECTED, BigDecimal.ZERO, 88L, "Not damaged", 0);
    }

    @Test
    void receiveReturn_success_replenishesStock() {
        AfterSaleRecord.AfterSaleItemRecord item = new AfterSaleRecord.AfterSaleItemRecord(9001L, orderItemId, 1, BigDecimal.valueOf(50));
        AfterSaleRecord record = new AfterSaleRecord(
                9001L, "AS9001", orderId, userId, AfterSaleType.RETURN_REFUND,
                AfterSaleStatus.APPROVED, "Reason", null, BigDecimal.valueOf(50),
                BigDecimal.valueOf(50), 88L, Instant.now(), "Approved", 1, Instant.now(), Instant.now(),
                List.of(item), List.of(), List.of()
        );
        when(repository.findById(9001L)).thenReturn(Optional.of(record));
        when(repository.updateStatus(9001L, AfterSaleStatus.COMPLETED, 1)).thenReturn(true);

        service.receiveReturn(77L, 9001L, 10L);

        verify(repository).replenishInventory(anyLong(), anyLong(), anyLong(), anyInt(), anyLong(), anyLong(), anyLong(), anyLong(), anyString(), anyString());
        verify(repository).updateStatus(9001L, AfterSaleStatus.COMPLETED, 1);
    }
}
