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
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

class OrderCancelAuthorityServiceTests {
    final OrderLifecycleRepository repository = mock(OrderLifecycleRepository.class);
    final TradeIdGenerator ids = mock(TradeIdGenerator.class);
    final TraceIdGenerator traces = mock(TraceIdGenerator.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final OrderLifecycleService service = new OrderLifecycleService(
            repository, ids, traces, principals);
    final LockedOrder pending = new LockedOrder(
            11, "O11", "PENDING_PAYMENT", 0, null, null,
            Instant.parse("2026-11-02T06:00:00Z"));
    final LockedOrder paid = new LockedOrder(
            11, "O11", "PAID", 0, null, null,
            Instant.parse("2026-11-02T06:00:00Z"));

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("order:cancel-own"))));
        when(repository.canCancelOwnOrder(7)).thenReturn(true);
        when(repository.lockOwnedOrder(7, 11)).thenReturn(Optional.of(pending));
        when(repository.findOutstandingReservations(11)).thenReturn(List.of());
        when(repository.cancelOrder(anyLong(), anyInt(), any())).thenReturn(true);
        when(ids.nextId()).thenReturn(21L);
        when(traces.next()).thenReturn("01M6DENCPWGNF0W56DXSTXSGG1");
    }

    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> cancel(), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).lockOwnedOrder(anyLong(), anyLong());
        verify(repository, never()).canCancelOwnOrder(anyLong());
        verify(repository, never()).cancelOrder(anyLong(), anyInt(), any());
    }

    @Test void forgedOrderGrantCannotReplaceFreshDatabaseGrant() {
        when(repository.canCancelOwnOrder(7)).thenReturn(false);
        expect(() -> cancel(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).lockOwnedOrder(anyLong(), anyLong());
        verify(repository, never()).cancelOrder(anyLong(), anyInt(), any());
    }

    @Test void actorMismatchIsDeniedBeforeWrite() {
        expect(() -> service.cancelOwned(8, 11, null), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).lockOwnedOrder(anyLong(), anyLong());
        verify(repository, never()).cancelOrder(anyLong(), anyInt(), any());
    }

    @Test void stillGrantedCancelSucceeds() {
        assertThat(service.cancelOwned(7, 11, null).status()).isEqualTo("CANCELLED");
        verify(repository, times(2)).canCancelOwnOrder(7);
        verify(repository).cancelOrder(11, 0, "Cancelled by customer");
        verify(repository).insertStatusTransition(any());
    }

    @Test void cancelThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(repository.canCancelOwnOrder(7)).thenAnswer(invocation -> !after.get());
        when(repository.cancelOrder(anyLong(), anyInt(), any())).thenAnswer(invocation -> {
            after.set(true);
            return true;
        });
        expect(() -> cancel(), ErrorCode.ACCESS_DENIED);
        verify(repository).cancelOrder(11, 0, "Cancelled by customer");
        verify(repository, never()).insertStatusTransition(any());
    }

    @Test void cancelThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("order:cancel-own"))));
        when(repository.canCancelOwnOrder(anyLong())).thenReturn(true);
        when(repository.cancelOrder(anyLong(), anyInt(), any())).thenAnswer(invocation -> {
            id.set(8);
            return true;
        });
        expect(() -> cancel(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).insertStatusTransition(any());
    }

    @Test void missingOrderThenRevocationIsDeniedNotNotFound() {
        when(repository.lockOwnedOrder(7, 11)).thenReturn(Optional.empty());
        when(repository.canCancelOwnOrder(7)).thenReturn(true, false);
        expect(() -> cancel(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).cancelOrder(anyLong(), anyInt(), any());
    }

    @Test void stillGrantedMissingOrderIsNotFound() {
        when(repository.lockOwnedOrder(7, 11)).thenReturn(Optional.empty());
        expect(() -> cancel(), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).cancelOrder(anyLong(), anyInt(), any());
    }

    @Test void conflictThenRevocationIsDeniedNotConflict() {
        when(repository.lockOwnedOrder(7, 11)).thenReturn(Optional.of(paid));
        when(repository.canCancelOwnOrder(7)).thenReturn(true, false);
        expect(() -> cancel(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).cancelOrder(anyLong(), anyInt(), any());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(repository.canCancelOwnOrder(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> cancel(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).cancelOrder(anyLong(), anyInt(), any());
    }

    void cancel() {
        service.cancelOwned(7, 11, null);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
