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
import com.example.smartmall.trade.application.OrderLifecycleService;
import com.example.smartmall.trade.domain.OrderLifecycleRepository;
import com.example.smartmall.trade.domain.OrderLifecycleRepository.LockedOrder;
import com.example.smartmall.trade.domain.TradeIdGenerator;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

class OrderConfirmAuthorityServiceTests {
    final OrderLifecycleRepository repository = mock(OrderLifecycleRepository.class);
    final TradeIdGenerator ids = mock(TradeIdGenerator.class);
    final TraceIdGenerator traces = mock(TraceIdGenerator.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final OrderLifecycleService service = new OrderLifecycleService(
            repository, ids, traces, principals);
    final LockedOrder shipped = new LockedOrder(
            11, "O11", "SHIPPED", 0, null, null,
            Instant.parse("2026-11-02T06:00:00Z"));
    final LockedOrder pending = new LockedOrder(
            11, "O11", "PENDING_PAYMENT", 0, null, null,
            Instant.parse("2026-11-02T06:00:00Z"));

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("order:confirm-own"))));
        when(repository.canConfirmOwnOrder(7)).thenReturn(true);
        when(repository.lockOwnedOrder(7, 11)).thenReturn(Optional.of(shipped));
        when(repository.completeOrder(anyLong(), anyInt(), any())).thenReturn(true);
        when(ids.nextId()).thenReturn(21L);
        when(traces.next()).thenReturn("01M6DENCPWGNF0W56DXSTXSGG1");
    }

    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> confirm(), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).lockOwnedOrder(anyLong(), anyLong());
        verify(repository, never()).canConfirmOwnOrder(anyLong());
        verify(repository, never()).completeOrder(anyLong(), anyInt(), any());
    }

    @Test void forgedOrderGrantCannotReplaceFreshDatabaseGrant() {
        when(repository.canConfirmOwnOrder(7)).thenReturn(false);
        expect(() -> confirm(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).lockOwnedOrder(anyLong(), anyLong());
        verify(repository, never()).completeOrder(anyLong(), anyInt(), any());
    }

    @Test void actorMismatchIsDeniedBeforeWrite() {
        expect(() -> service.confirmOwned(8, 11), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).lockOwnedOrder(anyLong(), anyLong());
        verify(repository, never()).completeOrder(anyLong(), anyInt(), any());
    }

    @Test void stillGrantedConfirmSucceeds() {
        assertThat(service.confirmOwned(7, 11).status()).isEqualTo("COMPLETED");
        verify(repository, times(2)).canConfirmOwnOrder(7);
        verify(repository).completeOrder(anyLong(), anyInt(), any());
        verify(repository).insertStatusTransition(any());
    }

    @Test void confirmThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(repository.canConfirmOwnOrder(7)).thenAnswer(invocation -> !after.get());
        when(repository.completeOrder(anyLong(), anyInt(), any())).thenAnswer(invocation -> {
            after.set(true);
            return true;
        });
        expect(() -> confirm(), ErrorCode.ACCESS_DENIED);
        verify(repository).completeOrder(anyLong(), anyInt(), any());
        verify(repository, never()).insertStatusTransition(any());
    }

    @Test void confirmThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("order:confirm-own"))));
        when(repository.canConfirmOwnOrder(anyLong())).thenReturn(true);
        when(repository.completeOrder(anyLong(), anyInt(), any())).thenAnswer(invocation -> {
            id.set(8);
            return true;
        });
        expect(() -> confirm(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).insertStatusTransition(any());
    }

    @Test void missingOrderThenRevocationIsDeniedNotNotFound() {
        when(repository.lockOwnedOrder(7, 11)).thenReturn(Optional.empty());
        when(repository.canConfirmOwnOrder(7)).thenReturn(true, false);
        expect(() -> confirm(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).completeOrder(anyLong(), anyInt(), any());
    }

    @Test void stillGrantedMissingOrderIsNotFound() {
        when(repository.lockOwnedOrder(7, 11)).thenReturn(Optional.empty());
        expect(() -> confirm(), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).completeOrder(anyLong(), anyInt(), any());
    }

    @Test void conflictThenRevocationIsDeniedNotConflict() {
        when(repository.lockOwnedOrder(7, 11)).thenReturn(Optional.of(pending));
        when(repository.canConfirmOwnOrder(7)).thenReturn(true, false);
        expect(() -> confirm(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).completeOrder(anyLong(), anyInt(), any());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(repository.canConfirmOwnOrder(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> confirm(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).completeOrder(anyLong(), anyInt(), any());
    }

    void confirm() {
        service.confirmOwned(7, 11);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
