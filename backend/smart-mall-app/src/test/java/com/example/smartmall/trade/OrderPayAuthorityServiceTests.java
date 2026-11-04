package com.example.smartmall.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.example.smartmall.trade.application.PaymentService;
import com.example.smartmall.trade.domain.PaymentRecord;
import com.example.smartmall.trade.domain.PaymentRepository;
import com.example.smartmall.trade.domain.PaymentRepository.PayableOrder;
import com.example.smartmall.trade.domain.TradeIdGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

class OrderPayAuthorityServiceTests {
    final PaymentRepository payments = mock(PaymentRepository.class);
    final TradeIdGenerator ids = mock(TradeIdGenerator.class);
    final TraceIdGenerator traces = mock(TraceIdGenerator.class);
    final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    final TransactionStatus status = mock(TransactionStatus.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final PaymentService service = new PaymentService(
            payments, ids, traces, new ObjectMapper(), transactions, principals);
    final PayableOrder pending = new PayableOrder(
            11, "O11", "PENDING_PAYMENT", new BigDecimal("99.90"), BigDecimal.ZERO, 0);
    final PayableOrder paid = new PayableOrder(
            11, "O11", "PAID", new BigDecimal("99.90"), new BigDecimal("99.90"), 1);
    final PaymentRecord record = new PaymentRecord(
            21, 7, "P21", 11, "MOCK", "SUCCESS", new BigDecimal("99.90"),
            "idem-1", "MOCK-P21", new byte[32], "MOCK_SUCCESS",
            Instant.parse("2026-11-02T07:00:00Z"),
            Instant.parse("2026-11-02T07:00:00Z"),
            Instant.parse("2026-11-02T07:00:00Z"));

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("order:pay-own"))));
        when(payments.canPayOwnOrder(7)).thenReturn(true);
        when(payments.findByIdempotencyKey(any())).thenReturn(Optional.empty(), Optional.empty(), Optional.of(record));
        when(payments.lockOwnedOrder(7, 11)).thenReturn(Optional.of(pending));
        when(payments.markOrderPaid(anyLong(), anyInt(), any())).thenReturn(true);
        when(ids.nextId()).thenReturn(21L, 22L);
        when(traces.next()).thenReturn("01M6DENCPWGNF0W56DXSTXSGG1");
        when(transactions.getTransaction(any())).thenReturn(status);
    }

    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> pay(), ErrorCode.UNAUTHORIZED);
        verify(payments, never()).findByIdempotencyKey(any());
        verify(payments, never()).canPayOwnOrder(anyLong());
        verify(payments, never()).insertPayment(any());
    }

    @Test void forgedOrderGrantCannotReplaceFreshDatabaseGrant() {
        when(payments.canPayOwnOrder(7)).thenReturn(false);
        expect(() -> pay(), ErrorCode.ACCESS_DENIED);
        verify(payments, never()).findByIdempotencyKey(any());
        verify(payments, never()).insertPayment(any());
    }

    @Test void actorMismatchIsDeniedBeforeWrite() {
        expect(() -> service.pay(8, "idem-1", 11, "SUCCESS"), ErrorCode.ACCESS_DENIED);
        verify(payments, never()).findByIdempotencyKey(any());
        verify(payments, never()).insertPayment(any());
    }

    @Test void stillGrantedPaySucceeds() {
        assertThat(service.pay(7, "idem-1", 11, "SUCCESS").replayed()).isFalse();
        verify(payments, times(3)).canPayOwnOrder(7);
        verify(payments).insertPayment(any());
        verify(payments).markOrderPaid(anyLong(), anyInt(), any());
        verify(payments).insertStatusLog(any());
    }

    @Test void payThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(payments.canPayOwnOrder(7)).thenAnswer(invocation -> !after.get());
        when(payments.markOrderPaid(anyLong(), anyInt(), any())).thenAnswer(invocation -> {
            after.set(true);
            return true;
        });
        expect(() -> pay(), ErrorCode.ACCESS_DENIED);
        verify(payments).insertPayment(any());
        verify(payments).markOrderPaid(anyLong(), anyInt(), any());
        verify(payments, never()).insertStatusLog(any());
    }

    @Test void payThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("order:pay-own"))));
        when(payments.canPayOwnOrder(anyLong())).thenReturn(true);
        when(payments.markOrderPaid(anyLong(), anyInt(), any())).thenAnswer(invocation -> {
            id.set(8);
            return true;
        });
        expect(() -> pay(), ErrorCode.ACCESS_DENIED);
        verify(payments, never()).insertStatusLog(any());
    }

    @Test void missingOrderThenRevocationIsDeniedNotNotFound() {
        when(payments.lockOwnedOrder(7, 11)).thenReturn(Optional.empty());
        when(payments.canPayOwnOrder(7)).thenReturn(true, true, false);
        expect(() -> pay(), ErrorCode.ACCESS_DENIED);
        verify(payments, never()).insertPayment(any());
    }

    @Test void stillGrantedMissingOrderIsNotFound() {
        when(payments.lockOwnedOrder(7, 11)).thenReturn(Optional.empty());
        expect(() -> pay(), ErrorCode.RESOURCE_NOT_FOUND);
        verify(payments, never()).insertPayment(any());
    }

    @Test void conflictThenRevocationIsDeniedNotConflict() {
        when(payments.lockOwnedOrder(7, 11)).thenReturn(Optional.of(paid));
        when(payments.canPayOwnOrder(7)).thenReturn(true, true, false);
        expect(() -> pay(), ErrorCode.ACCESS_DENIED);
        verify(payments, never()).insertPayment(any());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(payments.canPayOwnOrder(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> pay(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(payments, never()).insertPayment(any());
    }

    void pay() {
        service.pay(7, "idem-1", 11, "SUCCESS");
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
