package com.example.smartmall.fulfillment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.fulfillment.application.FulfillmentReadService;
import com.example.smartmall.fulfillment.application.InventoryLedgerCriteria;
import com.example.smartmall.fulfillment.application.InventoryManagementAuthorization;
import com.example.smartmall.fulfillment.domain.FulfillmentReadRepository;
import com.example.smartmall.fulfillment.domain.InventoryLedgerPage;
import com.example.smartmall.fulfillment.domain.InventoryManagementAccess;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class InventoryLedgerMissingAuthorityServiceTests {
    static final WarehouseAccessScope SCOPE = new WarehouseAccessScope(7, true);
    final InventoryManagementAccess access = mock(InventoryManagementAccess.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final FulfillmentReadRepository repository = mock(FulfillmentReadRepository.class);
    final FulfillmentReadService service = new FulfillmentReadService(repository,
            new InventoryManagementAuthorization(access, principals));

    void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("PLATFORM_ADMIN"), Set.of("inventory:manage"))));
        when(access.findCurrentScope(7)).thenReturn(Optional.of(SCOPE));
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }

    InventoryLedgerCriteria criteria() {
        return new InventoryLedgerCriteria(null, null);
    }

    @Test void missingPrincipalIsUnauthorizedBeforeLookup() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> service.listInventoryLedger("15", criteria()), ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(repository);
    }

    @Test void forgedPermissionsCannotReplaceFreshDatabaseGrant() {
        actor();
        when(access.findCurrentScope(7)).thenReturn(Optional.empty());
        expect(() -> service.listInventoryLedger("15", criteria()), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(repository);
    }

    @Test void invalidIdIsRejectedBeforeAuthorize() {
        expect(() -> service.listInventoryLedger("not-an-id", criteria()), ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(principals, access, repository);
    }

    @Test void missingInventoryStillGrantedIsNotFound() {
        actor();
        when(repository.canReadInventory(SCOPE, 15)).thenReturn(false);
        expect(() -> service.listInventoryLedger("15", criteria()), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).findInventoryLedger(any(), anyLong(), anyInt(), anyInt());
    }

    @Test void missingInventoryThenCurrentGrantRevocationIsDeniedNotFound() {
        actor();
        var after = new AtomicBoolean();
        when(access.findCurrentScope(7)).thenAnswer(i -> after.get() ? Optional.empty() : Optional.of(SCOPE));
        when(repository.canReadInventory(SCOPE, 15)).thenAnswer(i -> {
            after.set(true);
            return false;
        });
        expect(() -> service.listInventoryLedger("15", criteria()), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findInventoryLedger(any(), anyLong(), anyInt(), anyInt());
    }

    @Test void missingInventoryThenIdentityChangeIsDeniedNotFound() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("PLATFORM_ADMIN"), Set.of("inventory:manage"))));
        when(access.findCurrentScope(anyLong())).thenAnswer(i -> Optional.of(
                new WarehouseAccessScope(i.getArgument(0), true)));
        when(repository.canReadInventory(any(), eq(15L))).thenAnswer(i -> {
            id.set(8);
            return false;
        });
        expect(() -> service.listInventoryLedger("15", criteria()), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findInventoryLedger(any(), anyLong(), anyInt(), anyInt());
    }

    @Test void ledgerReadThenCurrentGrantRevocationIsDeniedNotFound() {
        actor();
        var after = new AtomicBoolean();
        when(access.findCurrentScope(7)).thenAnswer(i -> after.get() ? Optional.empty() : Optional.of(SCOPE));
        when(repository.canReadInventory(SCOPE, 15)).thenReturn(true).thenAnswer(i -> {
            after.set(true);
            return false;
        });
        when(repository.findInventoryLedger(SCOPE, 15, 1, 20))
                .thenReturn(new InventoryLedgerPage(15, List.of(), 0, 1, 20));
        expect(() -> service.listInventoryLedger("15", criteria()), ErrorCode.ACCESS_DENIED);
    }
}
