package com.example.smartmall.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
import com.example.smartmall.trade.application.CheckoutPreviewService;
import com.example.smartmall.trade.domain.CartItemValidity;
import com.example.smartmall.trade.domain.CartLine;
import com.example.smartmall.trade.domain.CartRepository;
import com.example.smartmall.trade.domain.CartSnapshot;
import com.example.smartmall.trade.domain.CheckoutAddressRevision;
import com.example.smartmall.trade.domain.CheckoutPreviewStore;
import com.example.smartmall.trade.domain.CheckoutPreviewTokenGenerator;
import com.example.smartmall.trade.domain.CheckoutRepository;
import com.example.smartmall.trade.infrastructure.CheckoutPreviewProperties;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

class CheckoutPreviewAuthorityServiceTests {
    final CartRepository carts = mock(CartRepository.class);
    final CheckoutRepository checkout = mock(CheckoutRepository.class);
    final CheckoutPreviewStore store = mock(CheckoutPreviewStore.class);
    final CheckoutPreviewTokenGenerator tokens = mock(CheckoutPreviewTokenGenerator.class);
    final CheckoutPreviewProperties properties = new CheckoutPreviewProperties(Duration.ofMinutes(10));
    final Clock clock = Clock.fixed(Instant.parse("2026-11-02T06:00:00Z"), ZoneOffset.UTC);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final CheckoutPreviewService service = new CheckoutPreviewService(
            carts, checkout, store, tokens, properties, clock, principals);
    final CheckoutAddressRevision address = new CheckoutAddressRevision(
            11, Instant.parse("2026-11-02T05:00:00Z"),
            new byte[] {1}, new byte[] {2}, new byte[] {3},
            "110000", "110100", "110105", new byte[] {4});
    final CartLine valid = new CartLine(
            1, 21, "Item", "SKU", Map.of("Color", "Black"), null,
            1, true, new BigDecimal("89.90"), 10, CartItemValidity.VALID);

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("order:create"))));
        when(checkout.canCreateOwnOrder(7)).thenReturn(true);
        when(checkout.findOwnedAddressRevision(7, 11)).thenReturn(Optional.of(address));
        when(carts.findActiveCart(7)).thenReturn(new CartSnapshot(List.of(valid)));
        when(tokens.nextToken()).thenReturn("preview-token");
    }

    @Test void missingPrincipalIsUnauthorizedBeforeFind() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> service.create(7, 11), ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(store, tokens);
        verify(checkout, never()).findOwnedAddressRevision(anyLong(), anyLong());
        verify(checkout, never()).canCreateOwnOrder(anyLong());
    }

    @Test void forgedOrderGrantCannotReplaceFreshDatabaseGrant() {
        when(checkout.canCreateOwnOrder(7)).thenReturn(false);
        expect(() -> service.create(7, 11), ErrorCode.ACCESS_DENIED);
        verify(checkout, never()).findOwnedAddressRevision(anyLong(), anyLong());
        verifyNoInteractions(store);
    }

    @Test void actorMismatchIsDeniedBeforeFind() {
        expect(() -> service.create(8, 11), ErrorCode.ACCESS_DENIED);
        verify(checkout, never()).findOwnedAddressRevision(anyLong(), anyLong());
        verifyNoInteractions(store);
    }

    @Test void stillGrantedPreviewSucceeds() {
        assertThat(service.create(7, 11).ready()).isTrue();
        verify(checkout, times(2)).canCreateOwnOrder(7);
        verify(store).save(any(), any(), any());
    }

    @Test void readThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(checkout.canCreateOwnOrder(7)).thenAnswer(i -> !after.get());
        when(carts.findActiveCart(7)).thenAnswer(i -> {
            after.set(true);
            return new CartSnapshot(List.of(valid));
        });
        expect(() -> service.create(7, 11), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(store);
    }

    @Test void readThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("order:create"))));
        when(checkout.canCreateOwnOrder(anyLong())).thenReturn(true);
        when(carts.findActiveCart(7)).thenAnswer(i -> {
            id.set(8);
            return new CartSnapshot(List.of(valid));
        });
        expect(() -> service.create(7, 11), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(store);
    }

    @Test void missingAddressThenRevocationIsDeniedNotNotFound() {
        when(checkout.findOwnedAddressRevision(7, 11)).thenReturn(Optional.empty());
        when(checkout.canCreateOwnOrder(7)).thenReturn(true, false);
        expect(() -> service.create(7, 11), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(store);
    }

    @Test void stillGrantedMissingAddressIsNotFound() {
        when(checkout.findOwnedAddressRevision(7, 11)).thenReturn(Optional.empty());
        expect(() -> service.create(7, 11), ErrorCode.RESOURCE_NOT_FOUND);
        verifyNoInteractions(store);
    }

    @Test void emptyCartThenRevocationIsDeniedNotConflict() {
        when(carts.findActiveCart(7)).thenReturn(CartSnapshot.empty());
        when(checkout.canCreateOwnOrder(7)).thenReturn(true, false);
        expect(() -> service.create(7, 11), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(store);
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(checkout.canCreateOwnOrder(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> service.create(7, 11), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verifyNoInteractions(store);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
