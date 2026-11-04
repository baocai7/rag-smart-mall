package com.example.smartmall.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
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
import com.example.smartmall.trade.domain.OrderPage;
import com.example.smartmall.trade.domain.OrderRepository;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

class OrderListAuthorityServiceTests {
    final OrderRepository orders = mock(OrderRepository.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final OrderReadService service = new OrderReadService(orders, principals);
    final OrderPage empty = new OrderPage(List.of(), 0, 20, 0, 0);

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("order:read-own"))));
        when(orders.canReadOwnOrder(7)).thenReturn(true);
        when(orders.findOwnedPage(eq(7L), isNull(), eq(0), eq(20))).thenReturn(empty);
    }

    @Test void missingPrincipalIsUnauthorizedBeforeFind() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> list(), ErrorCode.UNAUTHORIZED);
        verify(orders, never()).findOwnedPage(anyLong(), any(), anyInt(), anyInt());
        verify(orders, never()).canReadOwnOrder(anyLong());
    }

    @Test void forgedOrderGrantCannotReplaceFreshDatabaseGrant() {
        when(orders.canReadOwnOrder(7)).thenReturn(false);
        expect(() -> list(), ErrorCode.ACCESS_DENIED);
        verify(orders, never()).findOwnedPage(anyLong(), any(), anyInt(), anyInt());
    }

    @Test void actorMismatchIsDeniedBeforeFind() {
        expect(() -> service.listOwned(8, null, null, null), ErrorCode.ACCESS_DENIED);
        verify(orders, never()).findOwnedPage(anyLong(), any(), anyInt(), anyInt());
    }

    @Test void stillGrantedListSucceeds() {
        assertThat(service.listOwned(7, null, null, null).items()).isEmpty();
        verify(orders, times(2)).canReadOwnOrder(7);
        verify(orders).findOwnedPage(7, null, 0, 20);
    }

    @Test void readThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(orders.canReadOwnOrder(7)).thenAnswer(invocation -> !after.get());
        when(orders.findOwnedPage(eq(7L), isNull(), eq(0), eq(20))).thenAnswer(invocation -> {
            after.set(true);
            return empty;
        });
        expect(() -> list(), ErrorCode.ACCESS_DENIED);
    }

    @Test void readThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("order:read-own"))));
        when(orders.canReadOwnOrder(anyLong())).thenReturn(true);
        when(orders.findOwnedPage(eq(7L), isNull(), eq(0), eq(20))).thenAnswer(invocation -> {
            id.set(8);
            return empty;
        });
        expect(() -> list(), ErrorCode.ACCESS_DENIED);
    }

    @Test void invalidStatusIsRejectedBeforeFind() {
        expect(() -> service.listOwned(7, "NOPE", null, null), ErrorCode.VALIDATION_FAILED);
        verify(orders, never()).canReadOwnOrder(anyLong());
        verify(orders, never()).findOwnedPage(anyLong(), any(), anyInt(), anyInt());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(orders.canReadOwnOrder(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> list(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(orders, never()).findOwnedPage(anyLong(), any(), anyInt(), anyInt());
    }

    void list() {
        service.listOwned(7, null, null, null);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
