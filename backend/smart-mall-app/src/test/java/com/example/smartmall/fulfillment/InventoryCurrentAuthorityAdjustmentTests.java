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
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

class InventoryCurrentAuthorityAdjustmentTests {
    private static final WarehouseAccessScope SCOPE = new WarehouseAccessScope(956001, false);
    private static final AdjustInventoryCommand COMMAND =
            new AdjustInventoryCommand("15", 2, 4, "Cycle count", "956001-adjust");
    private final InventoryManagementAccess access = mock(InventoryManagementAccess.class);
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    private final InventoryAdjustmentRepository repository = mock(InventoryAdjustmentRepository.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final FulfillmentIdGenerator ids = mock(FulfillmentIdGenerator.class);
    private final TraceIdGenerator traces = mock(TraceIdGenerator.class);
    private final InventoryAdjustmentService service = new InventoryAdjustmentService(repository,
            ids, traces, new InventoryManagementAuthorization(access, principals),
            new ObjectMapper(), transactions);

    @BeforeEach
    void admit() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                956001, Set.of("PLATFORM_ADMIN"), Set.of("inventory:manage"))));
        when(access.findCurrentScope(956001)).thenReturn(Optional.of(SCOPE));
        when(transactions.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
        when(repository.lockAccessibleInventory(SCOPE, 15)).thenReturn(
                Optional.of(new LockedInventoryBalance(15, 11, 12, 20, 3, 4)));
        when(repository.findByIdempotencyKey(COMMAND.idempotencyKey())).thenReturn(Optional.empty());
        when(repository.updateOnHand(15, 4, 2)).thenReturn(true);
        when(ids.nextId()).thenReturn(956002L);
        when(traces.next()).thenReturn("01J00000000000000000000001");
    }

    @Test
    void adjustmentUsesDatabaseScopeAndShortReadCommittedTransaction() {
        var result = service.adjust(COMMAND);
        assertThat(result.adjustment().afterOnHand()).isEqualTo(22);
        assertThat(result.adjustment().actorUserId()).isEqualTo(956001);
        assertThat(result.replayed()).isFalse();
        var definition = ArgumentCaptor.forClass(TransactionDefinition.class);
        verify(transactions).getTransaction(definition.capture());
        assertThat(definition.getValue().getIsolationLevel())
                .isEqualTo(TransactionDefinition.ISOLATION_READ_COMMITTED);
        assertThat(definition.getValue().getTimeout()).isEqualTo(5);
        verify(repository, times(2)).lockAccessibleInventory(SCOPE, 15);
        verify(access, times(2)).findCurrentScope(956001);
        verify(transactions).commit(any());
    }

    @Test
    void revokedActorCannotTouchInventoryDespiteCachedAdministrator() {
        when(access.findCurrentScope(956001)).thenReturn(Optional.empty());
        assertCode(() -> service.adjust(COMMAND), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(repository);
        verify(transactions).rollback(any());
    }

    @Test
    void unauthorizedWarehouseCannotBeAdjusted() {
        when(repository.lockAccessibleInventory(SCOPE, 15)).thenReturn(Optional.empty());
        assertCode(() -> service.adjust(COMMAND), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).updateOnHand(anyLong(), anyInt(), anyInt());
    }

    @Test
    void revocationAfterLedgerWriteRollsBackTransaction() {
        doAnswer(invocation -> {
            when(access.findCurrentScope(956001)).thenReturn(Optional.empty());
            return null;
        }).when(repository).insertAdjustment(any());
        assertCode(() -> service.adjust(COMMAND), ErrorCode.ACCESS_DENIED);
        verify(repository).updateOnHand(15, 4, 2);
        verify(transactions).rollback(any());
        verify(transactions, never()).commit(any());
    }

    @Test
    void warehouseRevocationAfterWriteRollsBackTransaction() {
        when(repository.lockAccessibleInventory(SCOPE, 15)).thenReturn(
                Optional.of(new LockedInventoryBalance(15, 11, 12, 20, 3, 4)), Optional.empty());
        assertCode(() -> service.adjust(COMMAND), ErrorCode.RESOURCE_NOT_FOUND);
        verify(transactions).rollback(any());
    }

    @Test
    void replayRequiresFreshWarehouseAndAuthorityChecks() {
        InventoryAdjustment first = service.adjust(COMMAND).adjustment();
        clearInvocations(repository, access, transactions);
        when(repository.findByIdempotencyKey(COMMAND.idempotencyKey())).thenReturn(Optional.of(first));
        var replay = service.adjust(COMMAND);
        assertThat(replay.replayed()).isTrue();
        verify(repository, never()).updateOnHand(anyLong(), anyInt(), anyInt());
        verify(repository, times(2)).lockAccessibleInventory(SCOPE, 15);
        verify(access, times(2)).findCurrentScope(956001);
    }

    @Test
    void uniqueKeyRaceCannotReplayAfterActorRevocation() {
        doAnswer(invocation -> {
            when(access.findCurrentScope(956001)).thenReturn(Optional.empty());
            throw new DuplicateKeyException("raced idempotency key");
        }).when(repository).insertAdjustment(any());
        assertCode(() -> service.adjust(COMMAND), ErrorCode.ACCESS_DENIED);
        verify(repository, times(1)).findByIdempotencyKey(COMMAND.idempotencyKey());
        verify(transactions, times(2)).rollback(any());
    }

    @Test
    void ledgerFailureIsUnavailableAndDoesNotCommit() {
        doThrow(new DataAccessResourceFailureException("driver details"))
                .when(repository).insertAdjustment(any());
        assertCode(() -> service.adjust(COMMAND), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(transactions).rollback(any());
        verify(transactions, never()).commit(any());
    }

    @Test
    void reservedStockFloorStillRejectsNegativeAvailability() {
        assertCode(() -> service.adjust(new AdjustInventoryCommand("15", -18, 4,
                "Damaged", "956001-floor")), ErrorCode.BUSINESS_RULE_VIOLATION);
        verify(repository, never()).updateOnHand(anyLong(), anyInt(), anyInt());
    }

    private void assertCode(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                exception -> assertThat(exception.errorCode()).isEqualTo(code));
    }
}
