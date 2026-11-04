package com.example.smartmall.fulfillment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.fulfillment.application.AppendShipmentEventCommand;
import com.example.smartmall.fulfillment.application.FulfillmentManagementAuthorization;
import com.example.smartmall.fulfillment.application.ShipmentEventService;
import com.example.smartmall.fulfillment.domain.FulfillmentClaimRepository;
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
import com.example.smartmall.fulfillment.domain.FulfillmentManagementAccess;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class MockShipmentEventMissingAuthorityServiceTests {
    static final WarehouseAccessScope SCOPE = new WarehouseAccessScope(7, true);
    static final AppendShipmentEventCommand COMMAND = new AppendShipmentEventCommand(
            "19", "TRANSIT", Instant.parse("2026-11-02T01:00:00Z"), "Dock", "Synthetic mock parcel update", false);
    final FulfillmentShipmentRepository repository = mock(FulfillmentShipmentRepository.class);
    final FulfillmentClaimRepository warehouses = mock(FulfillmentClaimRepository.class);
    final FulfillmentManagementAccess access = mock(FulfillmentManagementAccess.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final ShipmentEventService service = new ShipmentEventService(repository, warehouses,
            mock(FulfillmentIdGenerator.class),
            new FulfillmentManagementAuthorization(access, principals));

    void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("PLATFORM_ADMIN"), Set.of("fulfillment:manage"))));
        when(access.findMockLogisticsScope(7)).thenReturn(Optional.of(SCOPE));
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }

    @Test void missingPrincipalIsUnauthorizedBeforeLookup() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> service.appendFromMockLogistics(COMMAND), ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(repository, warehouses);
        verifyNoInteractions(access);
    }

    @Test void forgedPermissionsCannotReplaceFreshDatabaseGrant() {
        actor();
        when(access.findMockLogisticsScope(7)).thenReturn(Optional.empty());
        expect(() -> service.appendFromMockLogistics(COMMAND), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(repository, warehouses);
    }

    @Test void invalidIdIsRejectedBeforeAuthorize() {
        expect(() -> service.appendFromMockLogistics(new AppendShipmentEventCommand(
                "not-an-id", "TRANSIT", Instant.parse("2026-11-02T01:00:00Z"), "Dock",
                "Synthetic mock parcel update", false)), ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(principals, access, repository, warehouses);
    }

    @Test void missingShipmentStillGrantedIsNotFound() {
        actor();
        when(repository.findShipment(19)).thenReturn(Optional.empty());
        expect(() -> service.appendFromMockLogistics(COMMAND), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).lockShipment(anyLong());
        verifyNoInteractions(warehouses);
    }

    @Test void missingShipmentThenCurrentGrantRevocationIsDeniedNotFound() {
        actor();
        var after = new AtomicBoolean();
        when(access.findMockLogisticsScope(7)).thenAnswer(i -> after.get() ? Optional.empty() : Optional.of(SCOPE));
        when(repository.findShipment(19)).thenAnswer(i -> {
            after.set(true);
            return Optional.empty();
        });
        expect(() -> service.appendFromMockLogistics(COMMAND), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).lockShipment(anyLong());
    }

    @Test void missingShipmentThenIdentityChangeIsDeniedNotFound() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("PLATFORM_ADMIN"), Set.of("fulfillment:manage"))));
        when(access.findMockLogisticsScope(anyLong())).thenAnswer(i -> Optional.of(
                new WarehouseAccessScope(i.getArgument(0), true)));
        when(repository.findShipment(19)).thenAnswer(i -> {
            id.set(8);
            return Optional.empty();
        });
        expect(() -> service.appendFromMockLogistics(COMMAND), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).lockShipment(anyLong());
    }

    @Test void missingEventTypeIsRejectedBeforeAuthorize() {
        expect(() -> service.appendFromMockLogistics(new AppendShipmentEventCommand(
                "19", "", Instant.parse("2026-11-02T01:00:00Z"), "Dock",
                "Synthetic mock parcel update", false)), ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(principals, access, repository, warehouses);
    }
}
