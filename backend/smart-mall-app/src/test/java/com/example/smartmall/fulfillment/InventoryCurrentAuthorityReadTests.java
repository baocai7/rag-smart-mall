package com.example.smartmall.fulfillment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.example.smartmall.fulfillment.application.*;
import com.example.smartmall.fulfillment.domain.*;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

class InventoryCurrentAuthorityReadTests {
    private static final WarehouseAccessScope SCOPE = new WarehouseAccessScope(956001, false);
    private final InventoryManagementAccess access = mock(InventoryManagementAccess.class);
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    private final FulfillmentReadRepository repository = mock(FulfillmentReadRepository.class);
    private final FulfillmentReadService service = new FulfillmentReadService(repository,
            new InventoryManagementAuthorization(access, principals));

    @BeforeEach
    void admit() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                956001, Set.of("PLATFORM_ADMIN"), Set.of("inventory:manage"))));
        when(access.findCurrentScope(956001)).thenReturn(Optional.of(SCOPE));
    }

    @Test
    void warehouseReadUsesShortReadCommittedReadOnlyTransaction() throws Exception {
        var transaction = FulfillmentReadService.class.getMethod("listWarehouses")
                .getAnnotation(Transactional.class);

        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isTrue();
        assertThat(transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    @Test
    void warehousesUseCurrentDatabaseScopeAndRecheck() {
        var rows = List.of(new WarehouseSummary(11, "A", "Warehouse A", null, "ENABLED"));
        when(repository.findWarehouses(SCOPE)).thenReturn(rows);
        assertThat(service.listWarehouses()).isEqualTo(rows);
        verify(access, times(2)).findCurrentScope(956001);
        verify(repository).findWarehouses(SCOPE);
    }

    @Test
    void inventoryReadUsesShortReadCommittedReadOnlyTransaction() throws Exception {
        var transaction = FulfillmentReadService.class.getMethod("listInventory", InventoryListCriteria.class)
                .getAnnotation(Transactional.class);

        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isTrue();
        assertThat(transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    @Test
    void inventoryPreservesFiltersAndCurrentScopedQuery() {
        var page = new InventoryBalancePage(List.of(), 0, 2, 10);
        when(repository.findInventory(eq(SCOPE), any())).thenReturn(page);
        assertThat(service.listInventory(new InventoryListCriteria("11", "12", " item ", "2", "10")))
                .isEqualTo(page);
        verify(repository).findInventory(SCOPE, new InventorySearchQuery(11L, 12L, "item", 2, 10));
        verify(access, times(2)).findCurrentScope(956001);
    }

    @Test
    void deniedCurrentActorDoesNotReadInventoryEvenWithCachedAdministrator() {
        when(access.findCurrentScope(956001)).thenReturn(Optional.empty());
        assertCode(service::listWarehouses, ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(repository);
    }

    @Test
    void revokedDuringReadReturnsNoPriorRows() {
        when(repository.findWarehouses(SCOPE)).thenAnswer(invocation -> {
            when(access.findCurrentScope(956001)).thenReturn(Optional.empty());
            return List.of(new WarehouseSummary(11, "A", "Private", null, "ENABLED"));
        });
        assertCode(service::listWarehouses, ErrorCode.ACCESS_DENIED);
    }

    @Test
    void ledgerReadUsesShortReadCommittedReadOnlyTransaction() throws Exception {
        var transaction = FulfillmentReadService.class.getMethod(
                        "listInventoryLedger", String.class, InventoryLedgerCriteria.class)
                .getAnnotation(Transactional.class);

        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isTrue();
        assertThat(transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    @Test
    void ledgerRechecksCurrentWarehouseAfterReading() {
        when(repository.canReadInventory(SCOPE, 15)).thenReturn(true, false);
        when(repository.findInventoryLedger(SCOPE, 15, 1, 20))
                .thenReturn(new InventoryLedgerPage(15, List.of(), 0, 1, 20));
        assertCode(() -> service.listInventoryLedger("15", new InventoryLedgerCriteria(null, null)),
                ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    void ledgerCannotReadAnotherWarehouse() {
        when(repository.canReadInventory(SCOPE, 15)).thenReturn(false);
        assertCode(() -> service.listInventoryLedger("15", new InventoryLedgerCriteria(null, null)),
                ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).findInventoryLedger(any(), anyLong(), anyInt(), anyInt());
    }

    @Test
    void inventoryDependencyFailureIsNotAnEmptyPage() {
        when(repository.findInventory(eq(SCOPE), any())).thenThrow(
                new DataAccessResourceFailureException("driver details"));
        assertCode(() -> service.listInventory(new InventoryListCriteria(null, null, null, null, null)),
                ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    private void assertCode(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                exception -> assertThat(exception.errorCode()).isEqualTo(code));
    }
}
