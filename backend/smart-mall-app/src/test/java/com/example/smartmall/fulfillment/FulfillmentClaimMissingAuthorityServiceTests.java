package com.example.smartmall.fulfillment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.fulfillment.application.FulfillmentClaimService;
import com.example.smartmall.fulfillment.application.FulfillmentManagementAuthorization;
import com.example.smartmall.fulfillment.domain.FulfillmentClaimRepository;
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
import com.example.smartmall.fulfillment.domain.FulfillmentManagementAccess;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.trade.application.OrderLifecycleService;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class FulfillmentClaimMissingAuthorityServiceTests {
    static final WarehouseAccessScope SCOPE = new WarehouseAccessScope(7, false);
    static final String ORDER = "19";
    static final String WAREHOUSE = "31";
    final FulfillmentClaimRepository repository = mock(FulfillmentClaimRepository.class);
    final FulfillmentManagementAccess access = mock(FulfillmentManagementAccess.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final OrderLifecycleService orders = mock(OrderLifecycleService.class);
    final FulfillmentClaimService service = new FulfillmentClaimService(
            repository, mock(FulfillmentIdGenerator.class),
            new FulfillmentManagementAuthorization(access, principals), orders);

    void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("PLATFORM_ADMIN"), Set.of("fulfillment:manage", "order:read-authorized"))));
        when(access.findCurrentScope(7)).thenReturn(Optional.of(SCOPE));
        when(repository.canAccessWarehouse(SCOPE, 31)).thenReturn(true);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }

    @Test void missingPrincipalIsUnauthorizedBeforeLookup() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> service.claim(ORDER, WAREHOUSE), ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(repository, orders);
    }

    @Test void forgedPermissionsCannotReplaceFreshDatabaseGrant() {
        actor();
        when(access.findCurrentScope(7)).thenReturn(Optional.empty());
        expect(() -> service.claim(ORDER, WAREHOUSE), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(repository, orders);
    }

    @Test void invalidOrderIdIsRejectedBeforeAuthorize() {
        expect(() -> service.claim("not-an-id", WAREHOUSE), ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(principals, access, repository, orders);
    }

    @Test void missingOrderStillGrantedIsNotFound() {
        actor();
        when(orders.startPickingByStaff(7, 19)).thenThrow(
                new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Order was not found."));
        expect(() -> service.claim(ORDER, WAREHOUSE), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).findExistingClaim(anyLong(), anyLong());
        verify(repository, never()).insertClaim(org.mockito.ArgumentMatchers.any());
    }

    @Test void missingOrderThenCurrentGrantRevocationIsDeniedNotFound() {
        actor();
        var after = new AtomicBoolean();
        when(access.findCurrentScope(7)).thenAnswer(i -> after.get() ? Optional.empty() : Optional.of(SCOPE));
        when(orders.startPickingByStaff(7, 19)).thenAnswer(i -> {
            after.set(true);
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Order was not found.");
        });
        expect(() -> service.claim(ORDER, WAREHOUSE), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).insertClaim(org.mockito.ArgumentMatchers.any());
    }

    @Test void missingOrderThenIdentityChangeIsDeniedNotFound() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("PLATFORM_ADMIN"), Set.of("fulfillment:manage", "order:read-authorized"))));
        when(access.findCurrentScope(anyLong())).thenAnswer(i -> Optional.of(
                new WarehouseAccessScope(i.getArgument(0), false)));
        when(repository.canAccessWarehouse(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(31L)))
                .thenReturn(true);
        when(orders.startPickingByStaff(7, 19)).thenAnswer(i -> {
            id.set(8);
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Order was not found.");
        });
        expect(() -> service.claim(ORDER, WAREHOUSE), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).insertClaim(org.mockito.ArgumentMatchers.any());
    }

    @Test void invalidWarehouseIdIsRejectedBeforeAuthorize() {
        expect(() -> service.claim(ORDER, "not-an-id"), ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(principals, access, repository, orders);
    }
}
