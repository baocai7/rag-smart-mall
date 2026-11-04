package com.example.smartmall.fulfillment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.fulfillment.application.FulfillmentManagementAuthorization;
import com.example.smartmall.fulfillment.application.FulfillmentShipmentService;
import com.example.smartmall.fulfillment.application.ShipFulfillmentCommand;
import com.example.smartmall.fulfillment.domain.FulfillmentClaimRepository;
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
import com.example.smartmall.fulfillment.domain.FulfillmentManagementAccess;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.LockedInventory;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.LockedShipment;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.ShipmentLine;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.ShipmentReference;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.example.smartmall.trade.application.OrderActionResult;
import com.example.smartmall.trade.application.OrderLifecycleService;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

class FulfillmentShipmentAuthorityTests {
    private final FulfillmentShipmentRepository repository = mock(FulfillmentShipmentRepository.class);
    private final FulfillmentClaimRepository warehouses = mock(FulfillmentClaimRepository.class);
    private final FulfillmentIdGenerator ids = mock(FulfillmentIdGenerator.class);
    private final FulfillmentManagementAuthorization authorization = mock(FulfillmentManagementAuthorization.class);
    private final OrderLifecycleService orders = mock(OrderLifecycleService.class);
    private final WarehouseAccessScope scope = new WarehouseAccessScope(7L, false);
    private final FulfillmentShipmentService service = service(authorization);
    private final ShipFulfillmentCommand command = new ShipFulfillmentCommand("19", " sf ", "Synthetic carrier", "SYN-19", 2);

    @ParameterizedTest
    @EnumSource(value = ErrorCode.class, names = {"UNAUTHORIZED", "ACCESS_DENIED", "DEPENDENCY_UNAVAILABLE"})
    void entryAuthorizationFailurePrecedesEveryBusinessReadAndWrite(ErrorCode error) {
        when(authorization.requireCurrentScope()).thenThrow(new ApiException(error, "Synthetic authorization rejection."));

        assertError(service, error);

        verifyNoInteractions(repository, warehouses, orders, ids);
    }

    @Test
    void unauthorizedInitialWarehouseDoesNotLockOrderOrMutateInventory() {
        when(authorization.requireCurrentScope()).thenReturn(scope);
        when(repository.findShipment(19L)).thenReturn(Optional.of(new ShipmentReference(19, 23, 31)));

        assertError(service, ErrorCode.ACCESS_DENIED);

        verify(warehouses).canAccessWarehouse(scope, 31L);
        verifyNoInteractions(orders, ids);
        verify(repository, never()).lockShipment(anyLong());
        verify(repository, never()).deductInventory(anyLong(), anyInt(), anyInt());
    }

    @Test
    void cachedAdministratorRoleDoesNotBypassCurrentScopedWarehouseAuthority() {
        var currentAccess = mock(FulfillmentManagementAccess.class);
        when(currentAccess.findCurrentScope(7L)).thenReturn(Optional.of(scope));
        var guard = new FulfillmentManagementAuthorization(currentAccess, () -> Optional.of(
                new CurrentPrincipal(7L, Set.of("PLATFORM_ADMIN"), Set.of("fulfillment:manage", "order:read-authorized"))));
        when(repository.findShipment(19L)).thenReturn(Optional.of(new ShipmentReference(19, 23, 31)));

        assertError(service(guard), ErrorCode.ACCESS_DENIED);

        verify(warehouses).canAccessWarehouse(new WarehouseAccessScope(7L, false), 31L);
        verifyNoInteractions(orders, ids);
    }

    @Test
    void successfulShipmentRechecksAfterAllInventoryShipmentEventAndOrderWrites() {
        ready();

        var result = service.ship(command);

        var order = inOrder(authorization, repository, warehouses, orders);
        order.verify(authorization).requireCurrentScope();
        order.verify(repository).findShipment(19L);
        order.verify(warehouses).canAccessWarehouse(scope, 31L);
        order.verify(repository).deductInventory(41L, 5, 2);
        order.verify(repository).insertInventoryDeduction(argThat(deduction ->
                deduction.actorUserId() == 7L && deduction.quantity() == 2));
        order.verify(repository).addShippedQuantity(51L, 2);
        order.verify(repository).markShipmentShipped(eq(19L), eq(2), eq("SF"),
                eq("Synthetic carrier"), eq("SYN-19"), any());
        order.verify(repository).insertShipmentEvent(argThat(event -> event.shipmentId() == 19L && event.eventType().equals("SHIPPED")));
        order.verify(orders).markShippedByStaff(7L, 23L, 4);
        order.verify(authorization).recheck(scope);
        order.verify(warehouses).canAccessWarehouse(scope, 31L);
        assertThat(result.shipmentStatus()).isEqualTo("SHIPPED");
        assertThat(result.shipmentVersion()).isEqualTo(3);
        assertThat(result.orderStatus()).isEqualTo("SHIPPED");
        assertThat(result.orderVersion()).isEqualTo(5);
        assertThat(result.inventoryChanges()).singleElement().satisfies(change -> {
            assertThat(change.beforeOnHand()).isEqualTo(9);
            assertThat(change.afterOnHand()).isEqualTo(7);
            assertThat(change.beforeReserved()).isEqualTo(4);
            assertThat(change.afterReserved()).isEqualTo(2);
            assertThat(change.version()).isEqualTo(6);
        });
    }

    @Test
    void partialOrderStillRechecksAfterShipmentEventWithoutChangingOrderStatus() {
        ready();
        when(repository.hasOutstandingReservations(23L)).thenReturn(true);

        var result = service.ship(command);

        var order = inOrder(repository, authorization);
        order.verify(repository).insertShipmentEvent(any());
        order.verify(authorization).recheck(scope);
        verify(orders, never()).markShippedByStaff(anyLong(), anyLong(), anyInt());
        assertThat(result.orderStatus()).isEqualTo("PICKING");
        assertThat(result.orderVersion()).isEqualTo(4);
    }

    @Test
    void revocationAfterRealWorkRejectsBeforeReturningSuccess() {
        ready();
        when(authorization.recheck(scope)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED, "Synthetic revocation."));

        assertError(service, ErrorCode.ACCESS_DENIED);

        var order = inOrder(repository, orders, authorization);
        order.verify(repository).insertShipmentEvent(any());
        order.verify(orders).markShippedByStaff(7L, 23L, 4);
        order.verify(authorization).recheck(scope);
        // Transaction rollback needs a database-backed gate; mocks only verify rejection and ordering.
    }

    @Test
    void warehouseReassignmentAfterWritesRejectsEvenWhenPermissionsRemain() {
        ready();
        when(warehouses.canAccessWarehouse(scope, 31L)).thenReturn(true, false);

        assertError(service, ErrorCode.ACCESS_DENIED);

        var order = inOrder(repository, orders, authorization, warehouses);
        order.verify(repository).insertShipmentEvent(any());
        order.verify(orders).markShippedByStaff(7L, 23L, 4);
        order.verify(authorization).recheck(scope);
        order.verify(warehouses).canAccessWarehouse(scope, 31L);
    }

    @Test
    void shipmentVersionConflictRetainsExistingConflictWithoutInventoryWrites() {
        ready();
        when(repository.lockShipment(19L)).thenReturn(Optional.of(new LockedShipment(19, 23, 31, "PICKING", 3)));

        assertError(service, ErrorCode.STATE_CONFLICT);

        verify(repository, never()).findShipmentLines(anyLong());
        verify(repository, never()).deductInventory(anyLong(), anyInt(), anyInt());
        verify(repository, never()).insertShipmentEvent(any());
        verify(orders, never()).markShippedByStaff(anyLong(), anyLong(), anyInt());
    }

    @Test
    void inventoryVersionConflictRetainsExistingConflictWithoutShipmentEvent() {
        ready();
        when(repository.deductInventory(41L, 5, 2)).thenReturn(false);

        assertError(service, ErrorCode.STATE_CONFLICT);

        verify(repository, never()).insertInventoryDeduction(any());
        verify(repository, never()).markShipmentShipped(anyLong(), anyInt(), anyString(), anyString(), anyString(), any());
        verify(repository, never()).insertShipmentEvent(any());
        verify(orders, never()).markShippedByStaff(anyLong(), anyLong(), anyInt());
    }

    @Test
    void duplicateTrackingNumberRetainsConflictInsteadOfReturningSuccess() {
        ready();
        when(repository.markShipmentShipped(eq(19L), eq(2), anyString(), anyString(), anyString(), any()))
                .thenThrow(new DuplicateKeyException("Synthetic tracking conflict."));

        assertError(service, ErrorCode.STATE_CONFLICT);

        verify(repository, never()).insertShipmentEvent(any());
        verify(orders, never()).markShippedByStaff(anyLong(), anyLong(), anyInt());
    }

    @Test
    void shipUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = FulfillmentShipmentService.class.getMethod("ship", ShipFulfillmentCommand.class)
                .getAnnotation(Transactional.class);

        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    @Test
    void duplicateInventoryDeductionRetainsConflictInsteadOfShippingAgain() {
        ready();
        org.mockito.Mockito.doThrow(new DuplicateKeyException("Synthetic deduction conflict."))
                .when(repository).insertInventoryDeduction(any());

        assertError(service, ErrorCode.STATE_CONFLICT);

        verify(repository, never()).addShippedQuantity(anyLong(), anyInt());
        verify(repository, never()).insertShipmentEvent(any());
        verify(orders, never()).markShippedByStaff(anyLong(), anyLong(), anyInt());
    }

    private void ready() {
        when(authorization.requireCurrentScope()).thenReturn(scope);
        when(authorization.recheck(scope)).thenReturn(scope);
        when(warehouses.canAccessWarehouse(scope, 31L)).thenReturn(true);
        when(repository.findShipment(19L)).thenReturn(Optional.of(new ShipmentReference(19, 23, 31)));
        when(repository.lockShipment(19L)).thenReturn(Optional.of(new LockedShipment(19, 23, 31, "PICKING", 2)));
        when(repository.findShipmentLines(19L)).thenReturn(List.of(new ShipmentLine(51, 61, 2)));
        when(repository.lockInventory(31L, 61L)).thenReturn(Optional.of(new LockedInventory(41, 31, 61, 9, 4, 5)));
        when(repository.deductInventory(41L, 5, 2)).thenReturn(true);
        when(repository.addShippedQuantity(51L, 2)).thenReturn(true);
        when(repository.markShipmentShipped(eq(19L), eq(2), anyString(), anyString(), anyString(), any())).thenReturn(true);
        when(orders.lockForShippingByStaff(23L)).thenReturn(new OrderActionResult(23, "PICKING", 4, null, null, false));
        when(orders.markShippedByStaff(7L, 23L, 4)).thenReturn(new OrderActionResult(23, "SHIPPED", 5, null, null, false));
        when(ids.nextId()).thenReturn(1001L, 1002L);
    }

    private FulfillmentShipmentService service(FulfillmentManagementAuthorization guard) {
        return new FulfillmentShipmentService(repository, warehouses, ids, new TraceIdGenerator(), guard, orders);
    }

    private void assertError(FulfillmentShipmentService target, ErrorCode code) {
        assertThatThrownBy(() -> target.ship(command)).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.errorCode()).isEqualTo(code));
    }
}
