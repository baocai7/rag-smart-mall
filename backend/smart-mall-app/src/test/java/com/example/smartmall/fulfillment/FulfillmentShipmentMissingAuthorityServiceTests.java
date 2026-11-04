package com.example.smartmall.fulfillment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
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
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.example.smartmall.trade.application.OrderLifecycleService;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class FulfillmentShipmentMissingAuthorityServiceTests {
    static final WarehouseAccessScope SCOPE = new WarehouseAccessScope(7, false);
    static final ShipFulfillmentCommand COMMAND = new ShipFulfillmentCommand(
            "19", "SF", "Synthetic carrier", "SYN-19", 1);
    final FulfillmentShipmentRepository repository = mock(FulfillmentShipmentRepository.class);
    final FulfillmentClaimRepository warehouses = mock(FulfillmentClaimRepository.class);
    final FulfillmentManagementAccess access = mock(FulfillmentManagementAccess.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final OrderLifecycleService orders = mock(OrderLifecycleService.class);
    final FulfillmentShipmentService service = new FulfillmentShipmentService(
            repository, warehouses, mock(FulfillmentIdGenerator.class), new TraceIdGenerator(),
            new FulfillmentManagementAuthorization(access, principals), orders);

    void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("PLATFORM_ADMIN"), Set.of("fulfillment:manage", "order:read-authorized"))));
        when(access.findCurrentScope(7)).thenReturn(Optional.of(SCOPE));
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }

    @Test void missingPrincipalIsUnauthorizedBeforeLookup() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> service.ship(COMMAND), ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(repository, warehouses, orders);
    }

    @Test void forgedPermissionsCannotReplaceFreshDatabaseGrant() {
        actor();
        when(access.findCurrentScope(7)).thenReturn(Optional.empty());
        expect(() -> service.ship(COMMAND), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(repository, warehouses, orders);
    }

    @Test void invalidIdIsRejectedBeforeAuthorize() {
        expect(() -> service.ship(new ShipFulfillmentCommand(
                "not-an-id", "SF", "Synthetic carrier", "SYN-19", 1)), ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(principals, access, repository, warehouses, orders);
    }

    @Test void missingShipmentStillGrantedIsNotFound() {
        actor();
        when(repository.findShipment(19)).thenReturn(Optional.empty());
        expect(() -> service.ship(COMMAND), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).lockShipment(anyLong());
        verifyNoInteractions(warehouses, orders);
    }

    @Test void missingShipmentThenCurrentGrantRevocationIsDeniedNotFound() {
        actor();
        var after = new AtomicBoolean();
        when(access.findCurrentScope(7)).thenAnswer(i -> after.get() ? Optional.empty() : Optional.of(SCOPE));
        when(repository.findShipment(19)).thenAnswer(i -> {
            after.set(true);
            return Optional.empty();
        });
        expect(() -> service.ship(COMMAND), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).lockShipment(anyLong());
        verifyNoInteractions(orders);
    }

    @Test void missingShipmentThenIdentityChangeIsDeniedNotFound() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("PLATFORM_ADMIN"), Set.of("fulfillment:manage", "order:read-authorized"))));
        when(access.findCurrentScope(anyLong())).thenAnswer(i -> Optional.of(
                new WarehouseAccessScope(i.getArgument(0), false)));
        when(repository.findShipment(19)).thenAnswer(i -> {
            id.set(8);
            return Optional.empty();
        });
        expect(() -> service.ship(COMMAND), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).lockShipment(anyLong());
        verifyNoInteractions(orders);
    }

    @Test void missingCarrierCodeIsRejectedBeforeAuthorize() {
        expect(() -> service.ship(new ShipFulfillmentCommand(
                "19", " ", "Synthetic carrier", "SYN-19", 1)), ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(principals, access, repository, warehouses, orders);
    }
}
