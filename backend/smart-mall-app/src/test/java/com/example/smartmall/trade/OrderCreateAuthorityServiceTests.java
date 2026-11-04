package com.example.smartmall.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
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
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.example.smartmall.trade.application.CheckoutPreviewService;
import com.example.smartmall.trade.application.OrderCreateService;
import com.example.smartmall.trade.domain.CheckoutAddressRevision;
import com.example.smartmall.trade.domain.CheckoutPreviewSnapshot;
import com.example.smartmall.trade.domain.CheckoutPreviewStore;
import com.example.smartmall.trade.domain.OrderAddressCiphers;
import com.example.smartmall.trade.domain.OrderRepository;
import com.example.smartmall.trade.domain.OrderRepository.InventoryRow;
import com.example.smartmall.trade.domain.OrderRepository.SkuSellableFacts;
import com.example.smartmall.trade.domain.PlacedOrder;
import com.example.smartmall.trade.domain.TradeIdGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

class OrderCreateAuthorityServiceTests {
    final CheckoutPreviewService preview = mock(CheckoutPreviewService.class);
    final CheckoutPreviewStore store = mock(CheckoutPreviewStore.class);
    final OrderRepository orders = mock(OrderRepository.class);
    final TradeIdGenerator ids = mock(TradeIdGenerator.class);
    final TraceIdGenerator traces = mock(TraceIdGenerator.class);
    @SuppressWarnings("unchecked")
    final ValueOperations<String, String> ops = mock(ValueOperations.class);
    final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    final TransactionStatus status = mock(TransactionStatus.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final OrderCreateService service = new OrderCreateService(
            preview, store, orders, ids, traces, redis, new ObjectMapper(), transactions, principals);
    final Instant addressAt = Instant.parse("2026-11-02T05:00:00Z");
    final CheckoutAddressRevision address = new CheckoutAddressRevision(
            11, addressAt, new byte[] {1}, new byte[] {2}, new byte[] {3},
            "110000", "110100", "110105", new byte[] {4});
    final CheckoutPreviewSnapshot snapshot = new CheckoutPreviewSnapshot(
            7, 11, addressAt,
            List.of(new CheckoutPreviewSnapshot.Item(21, 31, 1, new BigDecimal("89.90"))),
            new BigDecimal("89.90"), BigDecimal.ZERO, new BigDecimal("89.90"),
            Instant.parse("2026-11-02T06:00:00Z"), Instant.parse("2026-11-02T07:00:00Z"));
    final SkuSellableFacts facts = new SkuSellableFacts(
            21, 31, "PNO", "SKU", "Title", "{}", "img", null,
            new BigDecimal("89.90"), true, true, 10);
    final InventoryRow row = new InventoryRow(41, 51, 31, 10, 0, 10);
    final PlacedOrder placed = new PlacedOrder(
            100, "O100", 7, "PENDING_PAYMENT",
            Instant.parse("2026-11-02T06:00:00Z"), Instant.parse("2026-11-02T06:00:00Z"),
            null, new BigDecimal("89.90"), BigDecimal.ZERO, new BigDecimal("89.90"),
            "idem-1", new byte[32],
            new OrderAddressCiphers(
                    new byte[] {1}, new byte[] {2}, new byte[] {3},
                    "110000", "110100", "110105", new byte[] {4}, new byte[32]),
            List.of(), List.of());

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("order:create"))));
        when(orders.canCreateOwnOrder(7)).thenReturn(true);
        when(orders.findByUserAndIdempotencyKey(eq(7L), any()))
                .thenReturn(Optional.empty(), Optional.empty(), Optional.of(placed));
        when(orders.lockActiveUser(7)).thenReturn(true);
        when(orders.lockOwnedAddress(7, 11)).thenReturn(Optional.of(address));
        when(preview.requireValid(7, "tok")).thenReturn(snapshot);
        when(orders.findSkuSellableFacts(any())).thenReturn(List.of(facts));
        when(orders.lockInventoryRows(any())).thenReturn(List.of(row));
        when(ids.nextId()).thenReturn(100L, 101L, 102L, 103L, 104L, 105L);
        when(traces.next()).thenReturn("01M6DENCPWGNF0W56DXSTXSGG1");
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.setIfAbsent(any(), any(), any())).thenReturn(true);
        when(transactions.getTransaction(any())).thenReturn(status);
    }

    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> create(), ErrorCode.UNAUTHORIZED);
        verify(orders, never()).findByUserAndIdempotencyKey(anyLong(), any());
        verify(orders, never()).canCreateOwnOrder(anyLong());
        verify(orders, never()).insertOrder(any());
        verifyNoInteractions(preview, store);
    }

    @Test void forgedOrderGrantCannotReplaceFreshDatabaseGrant() {
        when(orders.canCreateOwnOrder(7)).thenReturn(false);
        expect(() -> create(), ErrorCode.ACCESS_DENIED);
        verify(orders, never()).findByUserAndIdempotencyKey(anyLong(), any());
        verify(orders, never()).insertOrder(any());
        verifyNoInteractions(preview, store);
    }

    @Test void actorMismatchIsDeniedBeforeWrite() {
        expect(() -> service.create(8, "idem-1", "tok", 11, null), ErrorCode.ACCESS_DENIED);
        verify(orders, never()).findByUserAndIdempotencyKey(anyLong(), any());
        verify(orders, never()).insertOrder(any());
        verifyNoInteractions(preview, store);
    }

    @Test void stillGrantedCreateSucceeds() {
        assertThat(service.create(7, "idem-1", "tok", 11, null).replayed()).isFalse();
        verify(orders, times(3)).canCreateOwnOrder(7);
        verify(orders).insertOrder(any());
        verify(orders).lockInventoryRows(any());
        verify(store).delete("tok");
    }

    @Test void insertThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(orders.canCreateOwnOrder(7)).thenAnswer(invocation -> !after.get());
        doAnswer(invocation -> {
            after.set(true);
            return null;
        }).when(orders).insertOrder(any());
        expect(() -> create(), ErrorCode.ACCESS_DENIED);
        verify(orders).insertOrder(any());
        verify(orders, never()).lockInventoryRows(any());
        verifyNoInteractions(store);
    }

    @Test void insertThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("order:create"))));
        when(orders.canCreateOwnOrder(anyLong())).thenReturn(true);
        doAnswer(invocation -> {
            id.set(8);
            return null;
        }).when(orders).insertOrder(any());
        expect(() -> create(), ErrorCode.ACCESS_DENIED);
        verify(orders).insertOrder(any());
        verify(orders, never()).lockInventoryRows(any());
    }

    @Test void missingUserThenRevocationIsDeniedNotNotFound() {
        when(orders.lockActiveUser(7)).thenReturn(false);
        when(orders.canCreateOwnOrder(7)).thenReturn(true, true, false);
        expect(() -> create(), ErrorCode.ACCESS_DENIED);
        verify(orders, never()).insertOrder(any());
    }

    @Test void missingAddressThenRevocationIsDeniedNotNotFound() {
        when(orders.lockOwnedAddress(7, 11)).thenReturn(Optional.empty());
        when(orders.canCreateOwnOrder(7)).thenReturn(true, true, false);
        expect(() -> create(), ErrorCode.ACCESS_DENIED);
        verify(orders, never()).insertOrder(any());
    }

    @Test void stillGrantedMissingAddressIsNotFound() {
        when(orders.lockOwnedAddress(7, 11)).thenReturn(Optional.empty());
        expect(() -> create(), ErrorCode.RESOURCE_NOT_FOUND);
        verify(orders, never()).insertOrder(any());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(orders.canCreateOwnOrder(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> create(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(orders, never()).insertOrder(any());
        verifyNoInteractions(preview, store);
    }

    void create() {
        service.create(7, "idem-1", "tok", 11, null);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
