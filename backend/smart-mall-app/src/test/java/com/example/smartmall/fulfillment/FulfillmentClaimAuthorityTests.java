package com.example.smartmall.fulfillment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.example.smartmall.fulfillment.application.FulfillmentClaimService;
import com.example.smartmall.fulfillment.application.FulfillmentManagementAuthorization;
import com.example.smartmall.fulfillment.domain.FulfillmentClaim;
import com.example.smartmall.fulfillment.domain.FulfillmentClaimRepository;
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.trade.application.OrderActionResult;
import com.example.smartmall.trade.application.OrderLifecycleService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

class FulfillmentClaimAuthorityTests {
    private static final long ACTOR = 957001, ORDER = 957010, WAREHOUSE = 957020, SHIPMENT = 957030;
    private static final WarehouseAccessScope SCOPE = new WarehouseAccessScope(ACTOR, false);
    private final FulfillmentClaimRepository repository = mock(FulfillmentClaimRepository.class);
    private final FulfillmentIdGenerator ids = mock(FulfillmentIdGenerator.class);
    private final FulfillmentManagementAuthorization authorization = mock(FulfillmentManagementAuthorization.class);
    private final OrderLifecycleService orders = mock(OrderLifecycleService.class);
    private final FulfillmentClaimService service = new FulfillmentClaimService(repository, ids, authorization, orders);

    @BeforeEach
    void admit() {
        when(authorization.requireCurrentScope()).thenReturn(SCOPE);
        when(authorization.recheck(SCOPE)).thenReturn(SCOPE);
        when(repository.canAccessWarehouse(SCOPE, WAREHOUSE)).thenReturn(true);
        when(repository.findExistingClaim(ORDER, WAREHOUSE)).thenReturn(Optional.empty());
        when(repository.findOutstandingLines(ORDER, WAREHOUSE)).thenReturn(
                List.of(new FulfillmentClaim.Line(957011, 2), new FulfillmentClaim.Line(957012, 1)));
        when(orders.startPickingByStaff(ACTOR, ORDER)).thenReturn(
                new OrderActionResult(ORDER, "PICKING", 8, null, null, false));
        when(ids.nextId()).thenReturn(SHIPMENT);
    }

    @Test
    void usesCurrentActorAndPreservesOrderStatusVersionAndClaimLines() {
        var result = service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE));
        assertThat(result.shipmentId()).isEqualTo(SHIPMENT);
        assertThat(result.orderId()).isEqualTo(ORDER);
        assertThat(result.warehouseId()).isEqualTo(WAREHOUSE);
        assertThat(result.shipmentStatus()).isEqualTo("PICKING");
        assertThat(result.orderStatus()).isEqualTo("PICKING");
        assertThat(result.orderVersion()).isEqualTo(8);
        assertThat(result.claimedAt()).isNotNull();
        assertThat(result.lines()).hasSize(2);
        assertThat(result.lines().getFirst().orderItemId()).isEqualTo(957011);
        assertThat(result.lines().getFirst().quantity()).isEqualTo(2);
        var inserted = ArgumentCaptor.forClass(FulfillmentClaim.class);
        verify(repository).insertClaim(inserted.capture());
        assertThat(inserted.getValue().shipmentNo()).isEqualTo(result.shipmentNo());
        assertThat(inserted.getValue().claimedAt()).isEqualTo(result.claimedAt());
        verify(orders).startPickingByStaff(ACTOR, ORDER);
    }

    @Test
    void usesGuardScopedWarehouseDecisionWithoutCachedAdministratorExpansion() {
        service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE));
        verify(repository, times(2)).canAccessWarehouse(SCOPE, WAREHOUSE);
        verify(repository, never()).canAccessWarehouse(new WarehouseAccessScope(ACTOR, true), WAREHOUSE);
    }

    @Test
    void currentAuthorityDeniedBeforeOrderOrRepositoryWork() {
        when(authorization.requireCurrentScope()).thenThrow(denied());
        assertCode(() -> service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(repository, orders, ids);
    }

    @Test
    void missingIdentityUsesGuardUnauthorizedResult() {
        when(authorization.requireCurrentScope()).thenThrow(
                new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."));
        assertCode(() -> service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)), ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(repository, orders, ids);
    }

    @Test
    void warehouseDeniedBeforeOrderTransition() {
        when(repository.canAccessWarehouse(SCOPE, WAREHOUSE)).thenReturn(false);
        assertCode(() -> service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(orders, ids);
        verify(repository, never()).findExistingClaim(anyLong(), anyLong());
        verify(repository, never()).insertClaim(any());
    }

    @Test
    void revocationAfterInsertRaisesRuntimeDenialInsideTransactionalMethod() {
        doAnswer(invocation -> {
            when(authorization.recheck(SCOPE)).thenThrow(denied());
            return null;
        }).when(repository).insertClaim(any());
        assertCode(() -> service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)), ErrorCode.ACCESS_DENIED);
        verify(repository).insertClaim(any());
        verify(authorization).recheck(SCOPE);
        // Direct invocation verifies refusal; SQL rollback belongs to the integration gate.
    }

    @Test
    void warehouseRevocationAfterInsertRaisesRuntimeDenial() {
        when(repository.canAccessWarehouse(SCOPE, WAREHOUSE)).thenReturn(true, false);
        assertCode(() -> service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)), ErrorCode.ACCESS_DENIED);
        verify(repository).insertClaim(any());
        verify(authorization).recheck(SCOPE);
    }

    @Test
    void authorizationThenWarehouseAreRecheckedAfterClaimInsertBoundary() {
        service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE));
        var sequence = inOrder(authorization, repository, orders);
        sequence.verify(authorization).requireCurrentScope();
        sequence.verify(repository).canAccessWarehouse(SCOPE, WAREHOUSE);
        sequence.verify(orders).startPickingByStaff(ACTOR, ORDER);
        sequence.verify(repository).findExistingClaim(ORDER, WAREHOUSE);
        sequence.verify(repository).findOutstandingLines(ORDER, WAREHOUSE);
        sequence.verify(repository).insertClaim(any());
        sequence.verify(authorization).recheck(SCOPE);
        sequence.verify(repository).canAccessWarehouse(SCOPE, WAREHOUSE);
    }

    @Test
    void alreadyClaimedGroupStillConflictsWithoutAnotherInsert() {
        when(repository.findExistingClaim(ORDER, WAREHOUSE)).thenReturn(Optional.of(SHIPMENT));
        assertCode(() -> service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)), ErrorCode.STATE_CONFLICT);
        verify(repository, never()).insertClaim(any());
        verify(repository, never()).findOutstandingLines(anyLong(), anyLong());
        verifyNoInteractions(ids);
    }

    @Test
    void emptyReservationsStillRejectWithoutClaimInsert() {
        when(repository.findOutstandingLines(ORDER, WAREHOUSE)).thenReturn(List.of());
        assertCode(() -> service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)),
                ErrorCode.BUSINESS_RULE_VIOLATION);
        verify(repository, never()).insertClaim(any());
        verifyNoInteractions(ids);
    }

    @Test
    void orderStateConflictPreventsClaimRepositoryWrites() {
        when(orders.startPickingByStaff(ACTOR, ORDER)).thenThrow(
                new ApiException(ErrorCode.STATE_CONFLICT, "Order status changed."));
        assertCode(() -> service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)), ErrorCode.STATE_CONFLICT);
        verify(repository, never()).findExistingClaim(anyLong(), anyLong());
        verify(repository, never()).insertClaim(any());
    }

    @Test
    void databaseAdministratorScopeCanBeUsedWithoutSeparateWarehouseMapping() {
        var administrator = new WarehouseAccessScope(ACTOR, true);
        when(authorization.requireCurrentScope()).thenReturn(administrator);
        when(authorization.recheck(administrator)).thenReturn(administrator);
        when(repository.canAccessWarehouse(administrator, WAREHOUSE)).thenReturn(true);
        assertThat(service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)).shipmentId()).isEqualTo(SHIPMENT);
        verify(repository, times(2)).canAccessWarehouse(administrator, WAREHOUSE);
    }

    @Test
    void invalidOrderIdStillFailsValidationWithoutDatabaseAuthorization() {
        assertCode(() -> service.claim("0", Long.toString(WAREHOUSE)), ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(authorization, repository, orders, ids);
    }

    @Test
    void overflowingWarehouseIdStillFailsValidation() {
        assertCode(() -> service.claim(Long.toString(ORDER), "9223372036854775808"), ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(authorization, repository, orders, ids);
    }

    @Test
    void databaseFailureKeepsOriginalGlobalErrorHandlingPath() {
        var unavailable = new DataAccessResourceFailureException("synthetic database unavailable");
        doThrow(unavailable).when(repository).insertClaim(any());
        assertThatThrownBy(() -> service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)))
                .isSameAs(unavailable);
        verify(authorization, never()).recheck(any());
    }

    @Test
    void claimRetainsRuntimeRollbackWithShortReadCommittedTransaction() throws Exception {
        var transaction = FulfillmentClaimService.class.getMethod("claim", String.class, String.class)
                .getAnnotation(Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
        assertThat(transaction.readOnly()).isFalse();
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current fulfillment authority is required.");
    }

    private void assertCode(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                exception -> assertThat(exception.errorCode()).isEqualTo(code));
    }
}
