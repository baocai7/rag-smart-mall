package com.example.smartmall.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

class OrderPaymentReadAuthorityServiceTests {
    final PaymentRepository payments = mock(PaymentRepository.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final PaymentService service = new PaymentService(
            payments, mock(TradeIdGenerator.class), mock(TraceIdGenerator.class),
            new ObjectMapper(), mock(PlatformTransactionManager.class), principals);
    final PaymentRecord record = new PaymentRecord(
            21, 7, "P21", 11, "MOCK", "SUCCESS", new BigDecimal("99.90"),
            "idem-1", "MOCK-P21", new byte[32], "MOCK_SUCCESS",
            Instant.parse("2026-11-02T07:00:00Z"),
            Instant.parse("2026-11-02T07:00:00Z"),
            Instant.parse("2026-11-02T07:00:00Z"));

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("order:read-own"))));
        when(payments.canReadOwnOrder(7)).thenReturn(true);
        when(payments.ownedOrderExists(7, 11)).thenReturn(true);
        when(payments.findLatestOwnedByOrder(7, 11)).thenReturn(Optional.of(record));
    }

    @Test void missingPrincipalIsUnauthorizedBeforeFind() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> latest(), ErrorCode.UNAUTHORIZED);
        verify(payments, never()).ownedOrderExists(anyLong(), anyLong());
        verify(payments, never()).canReadOwnOrder(anyLong());
        verify(payments, never()).findLatestOwnedByOrder(anyLong(), anyLong());
    }

    @Test void forgedOrderGrantCannotReplaceFreshDatabaseGrant() {
        when(payments.canReadOwnOrder(7)).thenReturn(false);
        expect(() -> latest(), ErrorCode.ACCESS_DENIED);
        verify(payments, never()).ownedOrderExists(anyLong(), anyLong());
        verify(payments, never()).findLatestOwnedByOrder(anyLong(), anyLong());
    }

    @Test void actorMismatchIsDeniedBeforeFind() {
        expect(() -> service.getLatestOwned(8, 11), ErrorCode.ACCESS_DENIED);
        verify(payments, never()).ownedOrderExists(anyLong(), anyLong());
        verify(payments, never()).findLatestOwnedByOrder(anyLong(), anyLong());
    }

    @Test void stillGrantedReadSucceeds() {
        assertThat(service.getLatestOwned(7, 11).id()).isEqualTo(21);
        verify(payments, times(2)).canReadOwnOrder(7);
        verify(payments).findLatestOwnedByOrder(7, 11);
    }

    @Test void readThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(payments.canReadOwnOrder(7)).thenAnswer(invocation -> !after.get());
        when(payments.findLatestOwnedByOrder(7, 11)).thenAnswer(invocation -> {
            after.set(true);
            return Optional.of(record);
        });
        expect(() -> latest(), ErrorCode.ACCESS_DENIED);
    }

    @Test void readThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("order:read-own"))));
        when(payments.canReadOwnOrder(anyLong())).thenReturn(true);
        when(payments.findLatestOwnedByOrder(7, 11)).thenAnswer(invocation -> {
            id.set(8);
            return Optional.of(record);
        });
        expect(() -> latest(), ErrorCode.ACCESS_DENIED);
    }

    @Test void missingOrderThenRevocationIsDeniedNotNotFound() {
        when(payments.ownedOrderExists(7, 11)).thenReturn(false);
        when(payments.canReadOwnOrder(7)).thenReturn(true, false);
        expect(() -> latest(), ErrorCode.ACCESS_DENIED);
        verify(payments, never()).findLatestOwnedByOrder(anyLong(), anyLong());
    }

    @Test void stillGrantedMissingOrderIsNotFound() {
        when(payments.ownedOrderExists(7, 11)).thenReturn(false);
        expect(() -> latest(), ErrorCode.RESOURCE_NOT_FOUND);
        verify(payments, never()).findLatestOwnedByOrder(anyLong(), anyLong());
    }

    @Test void stillGrantedMissingPaymentIsNotFound() {
        when(payments.findLatestOwnedByOrder(7, 11)).thenReturn(Optional.empty());
        expect(() -> latest(), ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(payments.canReadOwnOrder(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> latest(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(payments, never()).findLatestOwnedByOrder(anyLong(), anyLong());
    }

    void latest() {
        service.getLatestOwned(7, 11);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
