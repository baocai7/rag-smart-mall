package com.example.smartmall.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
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
import com.example.smartmall.trade.domain.CartSnapshot;
import com.example.smartmall.trade.domain.TradeIdGenerator;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

class CartReadAuthorityServiceTests {
    final CartRepository repository = mock(CartRepository.class);
    final TradeIdGenerator ids = mock(TradeIdGenerator.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final CartService service = new CartService(repository, ids, principals);

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("cart:manage-own"))));
        when(repository.canAccessOwnCart(7)).thenReturn(true);
        when(repository.findActiveCart(7)).thenReturn(CartSnapshot.empty());
    }

    @Test void missingPrincipalIsUnauthorizedBeforeFind() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(service::get, ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(ids);
        verify(repository, never()).findActiveCart(anyLong());
        verify(repository, never()).canAccessOwnCart(anyLong());
    }

    @Test void forgedCartGrantCannotReplaceFreshDatabaseGrant() {
        when(repository.canAccessOwnCart(7)).thenReturn(false);
        expect(service::get, ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findActiveCart(anyLong());
    }

    @Test void stillGrantedReadSucceeds() {
        assertThat(service.get().items()).isEmpty();
        verify(repository, times(2)).canAccessOwnCart(7);
        verify(repository).findActiveCart(7);
    }

    @Test void readThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(repository.canAccessOwnCart(7)).thenAnswer(i -> !after.get());
        when(repository.findActiveCart(7)).thenAnswer(i -> {
            after.set(true);
            return CartSnapshot.empty();
        });
        expect(service::get, ErrorCode.ACCESS_DENIED);
    }

    @Test void readThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("cart:manage-own"))));
        when(repository.canAccessOwnCart(anyLong())).thenReturn(true);
        when(repository.findActiveCart(7)).thenAnswer(i -> {
            id.set(8);
            return CartSnapshot.empty();
        });
        expect(service::get, ErrorCode.ACCESS_DENIED);
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(repository.canAccessOwnCart(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(service::get, ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).findActiveCart(anyLong());
    }

    @Test void listDatabaseFailureIsUnavailable() {
        when(repository.findActiveCart(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(service::get, ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
