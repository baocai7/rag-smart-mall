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
import com.example.smartmall.trade.application.OrderReadService;
import com.example.smartmall.trade.domain.OrderAddressCiphers;
import com.example.smartmall.trade.domain.OrderRepository;
import com.example.smartmall.trade.domain.PlacedOrder;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

class OrderDetailAuthorityServiceTests {
    final OrderRepository orders = mock(OrderRepository.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final OrderReadService service = new OrderReadService(orders, principals);
    final PlacedOrder placed = new PlacedOrder(
            11, "O11", 7, "PENDING_PAYMENT",
            Instant.parse("2026-11-02T06:00:00Z"), Instant.parse("2026-11-02T06:00:00Z"),
            null, new BigDecimal("89.90"), BigDecimal.ZERO, new BigDecimal("89.90"),
            "idem-1", new byte[32],
            new OrderAddressCiphers(
                    new byte[] {1}, new byte[] {2}, new byte[] {3},
                    "110000", "110100", "110105", new byte[] {4}, new byte[32]),
            List.of(), List.of());

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("order:read-own"))));
        when(orders.canReadOwnOrder(7)).thenReturn(true);
        when(orders.findOwnedById(7, 11)).thenReturn(Optional.of(placed));
    }

    @Test void missingPrincipalIsUnauthorizedBeforeFind() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> detail(), ErrorCode.UNAUTHORIZED);
        verify(orders, never()).findOwnedById(anyLong(), anyLong());
        verify(orders, never()).canReadOwnOrder(anyLong());
    }

    @Test void forgedOrderGrantCannotReplaceFreshDatabaseGrant() {
        when(orders.canReadOwnOrder(7)).thenReturn(false);
        expect(() -> detail(), ErrorCode.ACCESS_DENIED);
        verify(orders, never()).findOwnedById(anyLong(), anyLong());
    }

    @Test void actorMismatchIsDeniedBeforeFind() {
        expect(() -> service.getOwned(8, 11), ErrorCode.ACCESS_DENIED);
        verify(orders, never()).findOwnedById(anyLong(), anyLong());
    }

    @Test void stillGrantedReadSucceeds() {
        assertThat(service.getOwned(7, 11).id()).isEqualTo(11);
        verify(orders, times(2)).canReadOwnOrder(7);
        verify(orders).findOwnedById(7, 11);
    }

    @Test void readThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(orders.canReadOwnOrder(7)).thenAnswer(invocation -> !after.get());
        when(orders.findOwnedById(7, 11)).thenAnswer(invocation -> {
            after.set(true);
            return Optional.of(placed);
        });
        expect(() -> detail(), ErrorCode.ACCESS_DENIED);
    }

    @Test void readThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("order:read-own"))));
        when(orders.canReadOwnOrder(anyLong())).thenReturn(true);
        when(orders.findOwnedById(7, 11)).thenAnswer(invocation -> {
            id.set(8);
            return Optional.of(placed);
        });
        expect(() -> detail(), ErrorCode.ACCESS_DENIED);
    }

    @Test void missingOrderThenRevocationIsDeniedNotNotFound() {
        when(orders.findOwnedById(7, 11)).thenReturn(Optional.empty());
        when(orders.canReadOwnOrder(7)).thenReturn(true, false);
        expect(() -> detail(), ErrorCode.ACCESS_DENIED);
    }

    @Test void stillGrantedMissingOrderIsNotFound() {
        when(orders.findOwnedById(7, 11)).thenReturn(Optional.empty());
        expect(() -> detail(), ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(orders.canReadOwnOrder(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> detail(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(orders, never()).findOwnedById(anyLong(), anyLong());
    }

    void detail() {
        service.getOwned(7, 11);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
