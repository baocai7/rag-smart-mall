package com.example.smartmall.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.trade.application.CartService;
import com.example.smartmall.trade.domain.CartRepository;
import com.example.smartmall.trade.domain.CartSkuAvailability;
import com.example.smartmall.trade.domain.CartSnapshot;
import com.example.smartmall.trade.domain.TradeIdGenerator;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

class CartUpdateAuthorityServiceTests {
    final CartRepository repository = mock(CartRepository.class);
    final TradeIdGenerator ids = mock(TradeIdGenerator.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final CartService service = new CartService(repository, ids, principals);
    final CartSkuAvailability available = new CartSkuAvailability(
            11, new BigDecimal("89.90"), 120, true, true);

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("cart:manage-own"))));
        when(repository.canAccessOwnCart(7)).thenReturn(true);
        when(repository.lockActiveUser(7)).thenReturn(true);
        when(repository.findActiveCartId(7)).thenReturn(OptionalLong.of(21));
        when(repository.lockItemQuantity(21, 11)).thenReturn(OptionalInt.of(2));
        when(repository.findSkuAvailability(11)).thenReturn(Optional.of(available));
        when(repository.findActiveCart(7)).thenReturn(CartSnapshot.empty());
    }

    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> service.update(7, 11, 3, null), ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(ids);
        verify(repository, never()).lockActiveUser(anyLong());
        verify(repository, never()).updateItemQuantity(anyLong(), anyLong(), anyInt());
        verify(repository, never()).canAccessOwnCart(anyLong());
    }

    @Test void forgedCartGrantCannotReplaceFreshDatabaseGrant() {
        when(repository.canAccessOwnCart(7)).thenReturn(false);
        expect(() -> service.update(7, 11, 3, null), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).lockActiveUser(anyLong());
        verify(repository, never()).updateItemQuantity(anyLong(), anyLong(), anyInt());
    }

    @Test void actorMismatchIsDeniedBeforeWrite() {
        expect(() -> service.update(8, 11, 3, null), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).lockActiveUser(anyLong());
        verify(repository, never()).updateItemQuantity(anyLong(), anyLong(), anyInt());
    }

    @Test void stillGrantedUpdateSucceeds() {
        assertThat(service.update(7, 11, 3, null).items()).isEmpty();
        verify(repository, times(2)).canAccessOwnCart(7);
        verify(repository).updateItemQuantity(21, 11, 3);
    }

    @Test void updateThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(repository.canAccessOwnCart(7)).thenAnswer(i -> !after.get());
        doAnswer(i -> {
            after.set(true);
            return null;
        }).when(repository).updateItemQuantity(anyLong(), anyLong(), anyInt());
        expect(() -> service.update(7, 11, 3, null), ErrorCode.ACCESS_DENIED);
        verify(repository).updateItemQuantity(21, 11, 3);
    }

    @Test void updateThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("cart:manage-own"))));
        when(repository.canAccessOwnCart(anyLong())).thenReturn(true);
        doAnswer(i -> {
            id.set(8);
            return null;
        }).when(repository).updateItemQuantity(anyLong(), anyLong(), anyInt());
        expect(() -> service.update(7, 11, 3, null), ErrorCode.ACCESS_DENIED);
    }

    @Test void missingUserThenRevocationIsDeniedNotNotFound() {
        when(repository.lockActiveUser(7)).thenReturn(false);
        when(repository.canAccessOwnCart(7)).thenReturn(true, false);
        expect(() -> service.update(7, 11, 3, null), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateItemQuantity(anyLong(), anyLong(), anyInt());
    }

    @Test void missingItemThenRevocationIsDeniedNotNotFound() {
        when(repository.lockItemQuantity(21, 11)).thenReturn(OptionalInt.empty());
        when(repository.canAccessOwnCart(7)).thenReturn(true, false);
        expect(() -> service.update(7, 11, 3, null), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateItemQuantity(anyLong(), anyLong(), anyInt());
    }

    @Test void stillGrantedMissingItemIsNotFound() {
        when(repository.lockItemQuantity(21, 11)).thenReturn(OptionalInt.empty());
        expect(() -> service.update(7, 11, 3, null), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).updateItemQuantity(anyLong(), anyLong(), anyInt());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(repository.canAccessOwnCart(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> service.update(7, 11, 3, null), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).updateItemQuantity(anyLong(), anyLong(), anyInt());
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
