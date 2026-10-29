package com.example.smartmall.fulfillment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.example.smartmall.auth.application.UserAddressService;
import com.example.smartmall.fulfillment.application.FulfillmentManagementAuthorization;
import com.example.smartmall.fulfillment.application.FulfillmentQueueCriteria;
import com.example.smartmall.fulfillment.application.FulfillmentQueueService;
import com.example.smartmall.fulfillment.domain.FulfillmentOrderGroup;
import com.example.smartmall.fulfillment.domain.FulfillmentQueuePage;
import com.example.smartmall.fulfillment.domain.FulfillmentQueueQuery;
import com.example.smartmall.fulfillment.domain.FulfillmentQueueRepository;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

class FulfillmentQueueAuthorityTests {
    private static final WarehouseAccessScope SCOPE = new WarehouseAccessScope(958001, false);
    private static final Instant PAID = Instant.parse("2026-10-28T01:00:00Z");
    private static final Instant CREATED = PAID.minusSeconds(60);
    private static final FulfillmentQueueCriteria DEFAULTS = new FulfillmentQueueCriteria(null, null, null, null, null, null);
    private static final UserAddressService.OwnedAddressPlaintext MASKED = new UserAddressService.OwnedAddressPlaintext(
            "Synthetic ***", "138****0000", "11", "1101", "110101", "Masked ***");
    private final FulfillmentQueueRepository repository = mock(FulfillmentQueueRepository.class);
    private final UserAddressService addresses = mock(UserAddressService.class);
    private final FulfillmentManagementAuthorization authorization = mock(FulfillmentManagementAuthorization.class);
    private final FulfillmentQueueService service = new FulfillmentQueueService(repository, addresses, authorization);

    @BeforeEach
    void admit() {
        when(authorization.requireCurrentScope()).thenReturn(SCOPE);
        when(authorization.recheck(SCOPE)).thenReturn(SCOPE);
        when(repository.findQueue(eq(SCOPE), any())).thenReturn(new FulfillmentQueuePage(List.of(group()), 42, 2, 10));
        when(addresses.revealMaskedAddressSnapshot(any(), any(), any(), any(), any(), any())).thenReturn(MASKED);
    }

    @Test
    void preservesQueryFiltersPageAndMaskedRowMapping() {
        var criteria = new FulfillmentQueueCriteria(" 958020 ", " picking ",
                "2026-10-28T00:00:00Z", "2026-10-28T02:00:00Z", "2", "10");
        var result = service.list(criteria);
        verify(repository).findQueue(SCOPE, new FulfillmentQueueQuery(958020L, "PICKING",
                Instant.parse(criteria.paidFrom()), Instant.parse(criteria.paidTo()), 2, 10));
        assertThat(result.total()).isEqualTo(42);
        assertThat(result.page()).isEqualTo(2);
        assertThat(result.size()).isEqualTo(10);
        assertThat(result.items()).hasSize(1);
        var row = result.items().getFirst();
        assertThat(row.orderId()).isEqualTo(958010);
        assertThat(row.orderNo()).isEqualTo("SYNTHETIC-958010");
        assertThat(row.status()).isEqualTo("PICKING");
        assertThat(row.paidAt()).isEqualTo(PAID);
        assertThat(row.createdAt()).isEqualTo(CREATED);
        assertThat(row.version()).isEqualTo(8);
        assertThat(row.warehouse().id()).isEqualTo(958020);
        assertThat(row.recipient().receiver()).isEqualTo(MASKED.receiver());
        assertThat(row.recipient().phone()).isEqualTo(MASKED.phone());
        assertThat(row.recipient().detail()).isEqualTo(MASKED.detail());
        assertThat(row.lines().getFirst().skuId()).isEqualTo(958012);
        assertThat(row.lines().getFirst().orderedQuantity()).isEqualTo(3);
        assertThat(row.lines().getFirst().remainingQuantity()).isEqualTo(2);
        var ciphers = ArgumentCaptor.forClass(byte[].class);
        verify(addresses).revealMaskedAddressSnapshot(ciphers.capture(), ciphers.capture(), ciphers.capture(),
                eq("11"), eq("1101"), eq("110101"));
        assertThat(ciphers.getAllValues().get(0)).isEqualTo(new byte[] {1, 2});
        assertThat(ciphers.getAllValues().get(1)).isEqualTo(new byte[] {3, 4});
        assertThat(ciphers.getAllValues().get(2)).isEqualTo(new byte[] {5, 6});
    }

    @Test
    void forwardsScopedDatabaseDecisionWithoutCachedAdministratorExpansion() {
        service.list(DEFAULTS);
        verify(repository).findQueue(eq(SCOPE), any());
        verify(repository, never()).findQueue(eq(new WarehouseAccessScope(SCOPE.userId(), true)), any());
        verify(authorization).recheck(SCOPE);
    }

    @Test
    void currentDatabaseAdministratorCanUseGlobalWarehouseScope() {
        var administrator = new WarehouseAccessScope(SCOPE.userId(), true);
        when(authorization.requireCurrentScope()).thenReturn(administrator);
        when(authorization.recheck(administrator)).thenReturn(administrator);
        when(repository.findQueue(eq(administrator), any())).thenReturn(new FulfillmentQueuePage(List.of(), 0, 1, 20));
        assertThat(service.list(DEFAULTS).items()).isEmpty();
        verify(repository).findQueue(eq(administrator), any());
        verify(authorization).recheck(administrator);
        verifyNoInteractions(addresses);
    }

    @Test
    void defaultAndAllStatusParametersRemainCompatible() {
        service.list(DEFAULTS);
        verify(repository).findQueue(SCOPE, new FulfillmentQueueQuery(null, null, null, null, 1, 20));
        clearInvocations(repository);
        service.list(new FulfillmentQueueCriteria(" ", " all ", " ", " ", " ", " "));
        verify(repository).findQueue(SCOPE, new FulfillmentQueueQuery(null, null, null, null, 1, 20));
    }

    @Test
    void maximumPageSizeAndEqualTimeBoundsRemainAccepted() {
        service.list(new FulfillmentQueueCriteria("958020", "paid", PAID.toString(), PAID.toString(), "10000", "100"));
        verify(repository).findQueue(SCOPE, new FulfillmentQueueQuery(958020L, "PAID", PAID, PAID, 10000, 100));
    }

    @Test
    void entryDenialDoesNotReadRepositoryOrRevealAddresses() {
        when(authorization.requireCurrentScope()).thenThrow(denied());
        assertCode(() -> service.list(DEFAULTS), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(repository, addresses);
    }

    @Test
    void entryDependencyUnavailableDoesNotReadOrRevealAddresses() {
        when(authorization.requireCurrentScope()).thenThrow(
                new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Fulfillment authorization unavailable."));
        assertCode(() -> service.list(DEFAULTS), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verifyNoInteractions(repository, addresses);
    }

    @Test
    void revocationCommittedAfterQueryPreventsReturningMappedRows() {
        when(repository.findQueue(eq(SCOPE), any())).thenAnswer(invocation -> {
            when(authorization.recheck(SCOPE)).thenThrow(denied());
            return new FulfillmentQueuePage(List.of(group()), 1, 1, 20);
        });
        assertCode(() -> service.list(DEFAULTS), ErrorCode.ACCESS_DENIED);
        verify(authorization).recheck(SCOPE);
        // A direct unit invocation proves no view is returned, not SQL or TCP behavior.
    }

    @Test
    void revocationAfterMaskMappingStillPreventsAnyResultReturn() {
        when(addresses.revealMaskedAddressSnapshot(any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    when(authorization.recheck(SCOPE)).thenThrow(denied());
                    return MASKED;
                });
        assertCode(() -> service.list(DEFAULTS), ErrorCode.ACCESS_DENIED);
        var sequence = inOrder(authorization, repository, addresses);
        sequence.verify(authorization).requireCurrentScope();
        sequence.verify(repository).findQueue(eq(SCOPE), any());
        sequence.verify(addresses).revealMaskedAddressSnapshot(any(), any(), any(), any(), any(), any());
        sequence.verify(authorization).recheck(SCOPE);
    }

    @Test
    void changedAdministratorScopeAtFinalGuardDoesNotReturnPriorGlobalRows() {
        var administrator = new WarehouseAccessScope(SCOPE.userId(), true);
        when(authorization.requireCurrentScope()).thenReturn(administrator);
        when(repository.findQueue(eq(administrator), any()))
                .thenReturn(new FulfillmentQueuePage(List.of(group()), 1, 1, 20));
        when(authorization.recheck(administrator)).thenThrow(denied());
        assertCode(() -> service.list(DEFAULTS), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void emptyPageStillRechecksAuthorityWithoutAddressMapping() {
        when(repository.findQueue(eq(SCOPE), any())).thenReturn(new FulfillmentQueuePage(List.of(), 0, 1, 20));
        assertThat(service.list(DEFAULTS).items()).isEmpty();
        verify(authorization).recheck(SCOPE);
        verifyNoInteractions(addresses);
    }

    @Test
    void repositoryDependencyExceptionRetainsExistingGlobalErrorHandling() {
        var failure = new DataAccessResourceFailureException("synthetic database unavailable");
        when(repository.findQueue(eq(SCOPE), any())).thenThrow(failure);
        assertThatThrownBy(() -> service.list(DEFAULTS)).isSameAs(failure);
        verifyNoInteractions(addresses);
        verify(authorization, never()).recheck(any());
    }

    @Test
    void addressFailureDoesNotReturnPartialPage() {
        var failure = new IllegalStateException("synthetic address unavailable");
        when(addresses.revealMaskedAddressSnapshot(any(), any(), any(), any(), any(), any())).thenThrow(failure);
        assertThatThrownBy(() -> service.list(DEFAULTS)).isSameAs(failure);
        verify(authorization, never()).recheck(any());
    }

    @ParameterizedTest(name = "reject original invalid input: {0}")
    @MethodSource("invalidCriteria")
    void originalInvalidParametersRemainRejected(String name, FulfillmentQueueCriteria criteria) {
        assertCode(() -> service.list(criteria), ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(repository, addresses);
    }

    static Stream<Arguments> invalidCriteria() {
        return Stream.of(
                Arguments.of("zero warehouse", new FulfillmentQueueCriteria("0", null, null, null, null, null)),
                Arguments.of("overflow warehouse", new FulfillmentQueueCriteria("9223372036854775808", null, null, null, null, null)),
                Arguments.of("unknown status", new FulfillmentQueueCriteria(null, "SHIPPED", null, null, null, null)),
                Arguments.of("malformed instant", new FulfillmentQueueCriteria(null, null, "yesterday", null, null, null)),
                Arguments.of("reversed range", new FulfillmentQueueCriteria(null, null, "2026-10-29T00:00:00Z", "2026-10-28T00:00:00Z", null, null)),
                Arguments.of("zero page", new FulfillmentQueueCriteria(null, null, null, null, "0", null)),
                Arguments.of("excessive page", new FulfillmentQueueCriteria(null, null, null, null, "10001", null)),
                Arguments.of("noninteger page", new FulfillmentQueueCriteria(null, null, null, null, "1.5", null)),
                Arguments.of("zero size", new FulfillmentQueueCriteria(null, null, null, null, null, "0")),
                Arguments.of("excessive size", new FulfillmentQueueCriteria(null, null, null, null, null, "101")));
    }

    @Test
    void queueReadUsesShortReadCommittedReadOnlyTransaction() throws Exception {
        var transaction = FulfillmentQueueService.class.getMethod("list", FulfillmentQueueCriteria.class)
                .getAnnotation(Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isTrue();
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    private static FulfillmentOrderGroup group() {
        return new FulfillmentOrderGroup(958010, "SYNTHETIC-958010", "PICKING", PAID, CREATED, 8,
                958020, "SYNTHETIC-WH", "Synthetic warehouse", new byte[] {1, 2}, new byte[] {3, 4},
                "11", "1101", "110101", new byte[] {5, 6},
                List.of(new FulfillmentOrderGroup.Line(958011, 958012, "SKU-958012", "Synthetic item", "{}", 3, 2)));
    }

    private static ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current fulfillment management permission is required.");
    }

    private void assertCode(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                exception -> assertThat(exception.errorCode()).isEqualTo(code));
    }
}
