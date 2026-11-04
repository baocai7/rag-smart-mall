package com.example.smartmall.fulfillment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.fulfillment.application.AppendShipmentEventCommand;
import com.example.smartmall.fulfillment.application.FulfillmentManagementAuthorization;
import com.example.smartmall.fulfillment.application.ShipmentEventResult;
import com.example.smartmall.fulfillment.application.ShipmentEventService;
import com.example.smartmall.fulfillment.domain.FulfillmentClaimRepository;
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
import com.example.smartmall.fulfillment.domain.FulfillmentManagementAccess;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.LockedShipment;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.ShipmentEvent;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.ShipmentReference;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

class ShipmentEventAuthorityTests {
    private static final Instant TIME = Instant.parse("2026-10-29T06:00:00Z");
    private final FulfillmentShipmentRepository repository = mock(FulfillmentShipmentRepository.class);
    private final FulfillmentClaimRepository warehouses = mock(FulfillmentClaimRepository.class);
    private final FulfillmentIdGenerator ids = mock(FulfillmentIdGenerator.class);
    private final FulfillmentManagementAuthorization authorization = mock(FulfillmentManagementAuthorization.class);
    private final WarehouseAccessScope scope = new WarehouseAccessScope(7, false);
    private final ShipmentEventService service = new ShipmentEventService(repository, warehouses, ids, authorization);
    private final AppendShipmentEventCommand command = new AppendShipmentEventCommand(
            "19", " transit ", TIME, " Synthetic location ", " Synthetic parcel update ", false);

    @Test
    void mallAppendUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = ShipmentEventService.class.getMethod("append", AppendShipmentEventCommand.class)
                .getAnnotation(Transactional.class);

        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    @Test
    void mockAppendUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = ShipmentEventService.class.getMethod(
                "appendFromMockLogistics", AppendShipmentEventCommand.class)
                .getAnnotation(Transactional.class);

        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    @ParameterizedTest
    @CsvSource({"false,UNAUTHORIZED", "false,ACCESS_DENIED", "false,DEPENDENCY_UNAVAILABLE",
            "true,UNAUTHORIZED", "true,ACCESS_DENIED", "true,DEPENDENCY_UNAVAILABLE"})
    void currentAuthorizationFailurePrecedesBusinessAccess(boolean mockLogistics, ErrorCode code) {
        if (mockLogistics) when(authorization.requireMockLogisticsScope()).thenThrow(new ApiException(code, "Rejected."));
        else when(authorization.requireCurrentScope()).thenThrow(new ApiException(code, "Rejected."));

        assertError(mockLogistics, code);

        verifyNoInteractions(repository, warehouses, ids);
        verifyModeGuard(mockLogistics);
    }

    @ParameterizedTest
    @CsvSource({"NEW,false", "DUPLICATE,false", "RACE_DUPLICATE,false",
            "NEW,true", "DUPLICATE,true", "RACE_DUPLICATE,true"})
    void allThreeSuccessPathsUseMatchingFinalGuardAndWarehouseCheck(String branch, boolean mockLogistics) {
        ready(branch, mockLogistics);

        var result = invoke(mockLogistics);

        assertThat(result.replayed()).isEqualTo(!branch.equals("NEW"));
        assertThat(result.event().source()).isEqualTo(source(mockLogistics));
        assertThat(result.event().eventType()).isEqualTo("TRANSIT");
        assertThat(result.event().visibleToUser()).isFalse();
        assertThat(result.event().location()).isEqualTo("Synthetic location");
        assertThat(result.event().description()).isEqualTo("Synthetic parcel update");
        verifyModeGuard(mockLogistics);
        var order = inOrder(repository, authorization, warehouses);
        order.verify(repository).findDuplicateShipmentEvent(19, "TRANSIT", TIME,
                "Synthetic location", "Synthetic parcel update", false, source(mockLogistics));
        if (!branch.equals("DUPLICATE")) order.verify(repository).insertShipmentEvent(any());
        if (branch.equals("RACE_DUPLICATE")) order.verify(repository).findDuplicateShipmentEvent(19, "TRANSIT", TIME,
                "Synthetic location", "Synthetic parcel update", false, source(mockLogistics));
        if (mockLogistics) order.verify(authorization).recheckMockLogistics(scope);
        else order.verify(authorization).recheck(scope);
        order.verify(warehouses).canAccessWarehouse(scope, 31);
        if (branch.equals("DUPLICATE")) verify(repository, never()).insertShipmentEvent(any());
    }

    @ParameterizedTest
    @CsvSource({"NEW,false", "DUPLICATE,false", "RACE_DUPLICATE,false",
            "NEW,true", "DUPLICATE,true", "RACE_DUPLICATE,true"})
    void revocationRejectsEveryReturnBranchIncludingReplays(String branch, boolean mockLogistics) {
        ready(branch, mockLogistics);
        var rejection = new ApiException(ErrorCode.ACCESS_DENIED, "Revoked after business work.");
        if (mockLogistics) when(authorization.recheckMockLogistics(scope)).thenThrow(rejection);
        else when(authorization.recheck(scope)).thenThrow(rejection);

        assertError(mockLogistics, ErrorCode.ACCESS_DENIED);

        if (branch.equals("DUPLICATE")) verify(repository, never()).insertShipmentEvent(any());
        else verify(repository).insertShipmentEvent(any());
        // A mock cannot demonstrate rollback; the database gate verifies transaction facts.
    }

    @ParameterizedTest
    @CsvSource({"NEW,false", "DUPLICATE,false", "RACE_DUPLICATE,false",
            "NEW,true", "DUPLICATE,true", "RACE_DUPLICATE,true"})
    void finalWarehouseCheckRejectsEveryReturnBranchAfterAssignmentOrWarehouseStateChange(String branch, boolean mockLogistics) {
        ready(branch, mockLogistics);
        when(warehouses.canAccessWarehouse(scope, 31)).thenReturn(true, false);

        assertError(mockLogistics, ErrorCode.ACCESS_DENIED);

        var order = inOrder(authorization, warehouses);
        if (mockLogistics) order.verify(authorization).recheckMockLogistics(scope);
        else order.verify(authorization).recheck(scope);
        order.verify(warehouses).canAccessWarehouse(scope, 31);
    }

    @Test
    void cachedAdministratorCannotBypassCurrentMallWarehouseScope() {
        var current = mock(FulfillmentManagementAccess.class);
        when(current.findCurrentScope(7)).thenReturn(Optional.of(scope));
        var guard = new FulfillmentManagementAuthorization(current, () -> Optional.of(new CurrentPrincipal(
                7, Set.of("PLATFORM_ADMIN"), Set.of("fulfillment:manage", "order:read-authorized"))));
        var actualGuardService = new ShipmentEventService(repository, warehouses, ids, guard);
        when(repository.findShipment(19)).thenReturn(Optional.of(new ShipmentReference(19, 23, 31)));

        assertThatThrownBy(() -> actualGuardService.append(command)).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));

        verify(warehouses).canAccessWarehouse(new WarehouseAccessScope(7, false), 31);
        verify(repository, never()).lockShipment(anyLong());
        verifyNoInteractions(ids);
    }

    @Test
    void normalMallEventAllowsExplicitlyGrantedNonAdministratorRole() {
        ready("NEW", false);
        var current = mock(FulfillmentManagementAccess.class);
        when(current.findCurrentScope(7)).thenReturn(Optional.of(scope));
        var guard = new FulfillmentManagementAuthorization(current, () -> Optional.of(new CurrentPrincipal(
                7, Set.of("SYNTHETIC_DELIVERY"), Set.of("fulfillment:manage", "order:read-authorized"))));
        var actualGuardService = new ShipmentEventService(repository, warehouses, ids, guard);

        assertThat(actualGuardService.append(command).event().source()).isEqualTo("MALL");

        verify(current, times(2)).findCurrentScope(7);
        verify(current, never()).findMockLogisticsScope(anyLong());
    }

    @Test
    void mockEventUsesItsOwnDatabaseGrantPathWithoutOrderReadPermission() {
        ready("NEW", true);
        var current = mock(FulfillmentManagementAccess.class);
        var administrator = new WarehouseAccessScope(7, true);
        when(current.findMockLogisticsScope(7)).thenReturn(Optional.of(administrator));
        when(warehouses.canAccessWarehouse(administrator, 31)).thenReturn(true);
        var guard = new FulfillmentManagementAuthorization(current, () -> Optional.of(new CurrentPrincipal(
                7, Set.of("PLATFORM_ADMIN"), Set.of("fulfillment:manage"))));
        var actualGuardService = new ShipmentEventService(repository, warehouses, ids, guard);

        assertThat(actualGuardService.appendFromMockLogistics(command).event().source()).isEqualTo("MOCK_LOGISTICS");

        verify(current, times(2)).findMockLogisticsScope(7);
        verify(current, never()).findCurrentScope(anyLong());
    }

    @Test
    void cachedAdministratorCannotEnterMockModeAfterDatabaseAdministratorRevocation() {
        var current = mock(FulfillmentManagementAccess.class);
        when(current.findMockLogisticsScope(7)).thenReturn(Optional.empty());
        var guard = new FulfillmentManagementAuthorization(current, () -> Optional.of(new CurrentPrincipal(
                7, Set.of("PLATFORM_ADMIN"), Set.of("fulfillment:manage"))));
        var actualGuardService = new ShipmentEventService(repository, warehouses, ids, guard);

        assertThatThrownBy(() -> actualGuardService.appendFromMockLogistics(command))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));

        verifyNoInteractions(repository, warehouses, ids);
        verify(current, never()).findCurrentScope(anyLong());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void createdShipmentCannotReceiveAnEvent(boolean mockLogistics) {
        ready("NEW", mockLogistics);
        when(repository.lockShipment(19)).thenReturn(Optional.of(new LockedShipment(19, 23, 31, "CREATED", 0)));

        assertError(mockLogistics, ErrorCode.BUSINESS_RULE_VIOLATION);

        verify(repository, never()).findLatestShipmentEvent(anyLong());
        verify(repository, never()).insertShipmentEvent(any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void newEventEarlierThanLatestRemainsRejected(boolean mockLogistics) {
        ready("NEW", mockLogistics);
        when(repository.findLatestShipmentEvent(19)).thenReturn(Optional.of(event(12, TIME.plusSeconds(1), source(mockLogistics))));

        assertError(mockLogistics, ErrorCode.BUSINESS_RULE_VIOLATION);

        verify(repository, never()).insertShipmentEvent(any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void duplicateReplayKeepsItsOriginalPositionBeforeLatestTimeValidation(boolean mockLogistics) {
        ready("DUPLICATE", mockLogistics);
        when(repository.findLatestShipmentEvent(19)).thenReturn(Optional.of(event(12, TIME.plusSeconds(1), source(mockLogistics))));

        assertThat(invoke(mockLogistics).replayed()).isTrue();

        verify(repository, never()).findLatestShipmentEvent(anyLong());
        verify(repository, never()).insertShipmentEvent(any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void duplicateKeyWithoutMatchingEventRetainsOriginalFailure(boolean mockLogistics) {
        ready("NEW", mockLogistics);
        var failure = new DuplicateKeyException("Synthetic event constraint violation.");
        doThrow(failure).when(repository).insertShipmentEvent(any());

        assertThatThrownBy(() -> invoke(mockLogistics)).isSameAs(failure);

        if (mockLogistics) verify(authorization, never()).recheckMockLogistics(any());
        else verify(authorization, never()).recheck(any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void equalLatestTimestampRemainsAllowed(boolean mockLogistics) {
        ready("NEW", mockLogistics);
        when(repository.findLatestShipmentEvent(19)).thenReturn(Optional.of(event(12, TIME, source(mockLogistics))));

        assertThat(invoke(mockLogistics).replayed()).isFalse();

        verify(repository).insertShipmentEvent(any());
    }

    private void ready(String branch, boolean mockLogistics) {
        if (mockLogistics) {
            when(authorization.requireMockLogisticsScope()).thenReturn(scope);
            when(authorization.recheckMockLogistics(scope)).thenReturn(scope);
        } else {
            when(authorization.requireCurrentScope()).thenReturn(scope);
            when(authorization.recheck(scope)).thenReturn(scope);
        }
        when(warehouses.canAccessWarehouse(scope, 31)).thenReturn(true);
        when(repository.findShipment(19)).thenReturn(Optional.of(new ShipmentReference(19, 23, 31)));
        when(repository.lockShipment(19)).thenReturn(Optional.of(new LockedShipment(19, 23, 31, "SHIPPED", 0)));
        when(ids.nextId()).thenReturn(1001L);
        if (branch.equals("DUPLICATE")) {
            when(repository.findDuplicateShipmentEvent(19, "TRANSIT", TIME,
                    "Synthetic location", "Synthetic parcel update", false, source(mockLogistics)))
                    .thenReturn(Optional.of(event(11, TIME, source(mockLogistics))));
        } else if (branch.equals("RACE_DUPLICATE")) {
            when(repository.findDuplicateShipmentEvent(19, "TRANSIT", TIME,
                    "Synthetic location", "Synthetic parcel update", false, source(mockLogistics)))
                    .thenReturn(Optional.empty(), Optional.of(event(11, TIME, source(mockLogistics))));
            doThrow(new DuplicateKeyException("Synthetic concurrent event insert."))
                    .when(repository).insertShipmentEvent(any());
        } else {
            when(repository.findDuplicateShipmentEvent(19, "TRANSIT", TIME,
                    "Synthetic location", "Synthetic parcel update", false, source(mockLogistics)))
                    .thenReturn(Optional.empty());
        }
    }

    private ShipmentEvent event(long id, Instant time, String source) {
        return new ShipmentEvent(id, 19, "TRANSIT", time, "Synthetic location", "Synthetic parcel update", false, source);
    }

    private void verifyModeGuard(boolean mockLogistics) {
        if (mockLogistics) {
            verify(authorization, never()).requireCurrentScope();
            verify(authorization, never()).recheck(any());
        } else {
            verify(authorization, never()).requireMockLogisticsScope();
            verify(authorization, never()).recheckMockLogistics(any());
        }
    }

    private ShipmentEventResult invoke(boolean mockLogistics) {
        return mockLogistics ? service.appendFromMockLogistics(command) : service.append(command);
    }

    private void assertError(boolean mockLogistics, ErrorCode code) {
        assertThatThrownBy(() -> invoke(mockLogistics)).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.errorCode()).isEqualTo(code));
    }

    private String source(boolean mockLogistics) { return mockLogistics ? "MOCK_LOGISTICS" : "MALL"; }
}
