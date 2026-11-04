package com.example.smartmall.fulfillment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.fulfillment.application.AdjustInventoryCommand;
import com.example.smartmall.fulfillment.application.InventoryAdjustmentService;
import com.example.smartmall.fulfillment.application.InventoryManagementAuthorization;
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
import com.example.smartmall.fulfillment.domain.InventoryAdjustmentRepository;
import com.example.smartmall.fulfillment.domain.InventoryManagementAccess;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

class InventoryAdjustmentMissingAuthorityServiceTests {
    static final WarehouseAccessScope SCOPE = new WarehouseAccessScope(7, true);
    static final AdjustInventoryCommand COMMAND =
            new AdjustInventoryCommand("15", 1, 1, "Synthetic count", "adj-missing");
    final InventoryManagementAccess access = mock(InventoryManagementAccess.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final InventoryAdjustmentRepository repository = mock(InventoryAdjustmentRepository.class);
    final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    final InventoryAdjustmentService service = new InventoryAdjustmentService(repository,
            mock(FulfillmentIdGenerator.class), mock(TraceIdGenerator.class),
            new InventoryManagementAuthorization(access, principals), new ObjectMapper(), transactions);

    @BeforeEach void tx() {
        when(transactions.getTransaction(any())).thenAnswer(i -> new SimpleTransactionStatus());
    }

    void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("PLATFORM_ADMIN"), Set.of("inventory:manage"))));
        when(access.findCurrentScope(7)).thenReturn(Optional.of(SCOPE));
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }

    @Test void adjustUsesShortReadCommittedWriteTransaction() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> service.adjust(COMMAND), ErrorCode.UNAUTHORIZED);
        var definition = ArgumentCaptor.forClass(TransactionDefinition.class);
        verify(transactions).getTransaction(definition.capture());
        assertThat(definition.getValue().getPropagationBehavior())
                .isEqualTo(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        assertThat(definition.getValue().getIsolationLevel())
                .isEqualTo(TransactionDefinition.ISOLATION_READ_COMMITTED);
        assertThat(definition.getValue().getTimeout()).isEqualTo(5);
    }

    @Test void missingPrincipalIsUnauthorizedBeforeLookup() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> service.adjust(COMMAND), ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(repository);
    }

    @Test void forgedPermissionsCannotReplaceFreshDatabaseGrant() {
        actor();
        when(access.findCurrentScope(7)).thenReturn(Optional.empty());
        expect(() -> service.adjust(COMMAND), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(repository);
    }

    @Test void invalidIdIsRejectedBeforeAuthorize() {
        expect(() -> service.adjust(new AdjustInventoryCommand("not-an-id", 1, 1, "Synthetic count", "adj-missing")),
                ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(principals, access, repository);
    }

    @Test void missingInventoryStillGrantedIsNotFound() {
        actor();
        when(repository.lockAccessibleInventory(SCOPE, 15)).thenReturn(Optional.empty());
        expect(() -> service.adjust(COMMAND), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).updateOnHand(anyLong(), anyInt(), anyInt());
    }

    @Test void missingInventoryThenCurrentGrantRevocationIsDeniedNotFound() {
        actor();
        var after = new AtomicBoolean();
        when(access.findCurrentScope(7)).thenAnswer(i -> after.get() ? Optional.empty() : Optional.of(SCOPE));
        when(repository.lockAccessibleInventory(SCOPE, 15)).thenAnswer(i -> {
            after.set(true);
            return Optional.empty();
        });
        expect(() -> service.adjust(COMMAND), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateOnHand(anyLong(), anyInt(), anyInt());
    }

    @Test void missingInventoryThenIdentityChangeIsDeniedNotFound() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("PLATFORM_ADMIN"), Set.of("inventory:manage"))));
        when(access.findCurrentScope(anyLong())).thenAnswer(i -> Optional.of(
                new WarehouseAccessScope(i.getArgument(0), true)));
        when(repository.lockAccessibleInventory(any(), org.mockito.ArgumentMatchers.eq(15L))).thenAnswer(i -> {
            id.set(8);
            return Optional.empty();
        });
        expect(() -> service.adjust(COMMAND), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateOnHand(anyLong(), anyInt(), anyInt());
    }

    @Test void missingIdempotencyKeyIsRejectedBeforeAuthorize() {
        expect(() -> service.adjust(new AdjustInventoryCommand("15", 1, 1, "Synthetic count", null)),
                ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(principals, access, repository);
    }
}
