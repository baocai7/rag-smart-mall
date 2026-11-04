package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.catalog.application.BrandWriteService;
import com.example.smartmall.catalog.application.CreateBrandCommand;
import com.example.smartmall.catalog.application.UpdateBrandCommand;
import com.example.smartmall.catalog.application.UpdateBrandStatusCommand;
import com.example.smartmall.catalog.domain.BrandIdGenerator;
import com.example.smartmall.catalog.domain.BrandRecord;
import com.example.smartmall.catalog.domain.BrandRepository;
import com.example.smartmall.catalog.domain.ManagedBrand;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BrandWriteServiceTests {
    final BrandRepository repository = mock(BrandRepository.class);
    final BrandIdGenerator ids = mock(BrandIdGenerator.class);
    final ProductAdministrationRepository reads = mock(ProductAdministrationRepository.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final BrandWriteService service = new BrandWriteService(repository, ids, reads, principals);
    final UpdateBrandCommand command = new UpdateBrandCommand("Updated brand", false, null, null, 1L, 7);
    final CreateBrandCommand createCommand = new CreateBrandCommand("BRAND_OK", "Created brand", null, 0, 7);
    final UpdateBrandStatusCommand statusCommand = new UpdateBrandStatusCommand(false, 1L, 7);
    final BrandRecord current = new BrandRecord(9, "CODE", "Old brand", "desc", 1, "ENABLED", 1);
    final BrandRecord disabled = new BrandRecord(9, "CODE", "Old brand", "desc", 1, "DISABLED", 1);
    final ManagedBrand managed = new ManagedBrand(9, "CODE", "Updated brand", null, "desc", 1, true, 0, 2);
    final ManagedBrand created = new ManagedBrand(99, "BRAND_OK", "Created brand", null, null, 0, false, 0, 0);

    @BeforeEach void setup() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(reads.mayManage(7)).thenReturn(true);
        when(repository.findForUpdate(9)).thenReturn(Optional.of(current));
        when(repository.update(9, "Updated brand", "desc", 1, 1)).thenReturn(true);
        when(repository.findManagedById(9)).thenReturn(Optional.of(managed));
        when(ids.nextId()).thenReturn(99L);
        when(repository.existsCode(anyString(), anyLong())).thenReturn(false);
        when(repository.findManagedById(99)).thenReturn(Optional.of(created));
        when(repository.hasOnSaleProduct(9)).thenReturn(false);
        when(repository.updateStatus(9, "DISABLED", 1)).thenReturn(true);
        when(repository.hasProductReference(9)).thenReturn(false);
        when(repository.softDelete(9, 1)).thenReturn(true);
    }

    @Test void createUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = BrandWriteService.class.getMethod("create", CreateBrandCommand.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(10);
    }

    @Test void updateUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = BrandWriteService.class.getMethod("update", long.class, UpdateBrandCommand.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(10);
    }

    @Test void updateStatusUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = BrandWriteService.class.getMethod("updateStatus", long.class, UpdateBrandStatusCommand.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(10);
    }

    @Test void deleteUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = BrandWriteService.class.getMethod("delete", long.class, long.class, long.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(10);
    }

    @Test void missingBrandThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(repository.findForUpdate(9)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        expect(() -> service.update(9, command), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).update(anyLong(), anyString(), nullable(String.class), anyInt(), anyLong());
    }

    @Test void missingBrandWhenStillAuthorizedIsNotFound() {
        when(repository.findForUpdate(9)).thenReturn(Optional.empty());
        expect(() -> service.update(9, command), ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test void updateThenCurrentGrantRevocationWithholdsTheWrite() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        doAnswer(i -> { after.set(true); return true; }).when(repository)
                .update(9, "Updated brand", "desc", 1, 1);
        expect(() -> service.update(9, command), ErrorCode.ACCESS_DENIED);
        verify(repository).update(9, "Updated brand", "desc", 1, 1);
    }

    @Test void invalidNameIsRejectedBeforeAuthorization() {
        expect(() -> service.update(9, new UpdateBrandCommand("", false, null, null, 1L, 7)),
                ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
        verify(repository, never()).findForUpdate(anyLong());
    }

    @Test void missingVersionIsRejectedBeforeAuthorization() {
        expect(() -> service.update(9, new UpdateBrandCommand("Updated brand", false, null, null, null, 7)),
                ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
    }

    @Test void actorMismatchIsDeniedBeforeFind() {
        expect(() -> service.update(9, new UpdateBrandCommand("Updated brand", false, null, null, 1L, 8)),
                ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findForUpdate(anyLong());
    }

    @Test void authorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.update(9, command)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
    }

    @Test void invalidCodeIsRejectedBeforeAuthorization() {
        expect(() -> service.create(new CreateBrandCommand("???", "Created brand", null, 0, 7)),
                ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
        verify(repository, never()).insert(anyLong(), anyString(), anyString(), nullable(String.class), anyInt());
    }

    @Test void invalidCreateNameIsRejectedBeforeAuthorization() {
        expect(() -> service.create(new CreateBrandCommand("BRAND_OK", "", null, 0, 7)),
                ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
        verify(repository, never()).insert(anyLong(), anyString(), anyString(), nullable(String.class), anyInt());
    }

    @Test void createThenCurrentGrantRevocationWithholdsTheRow() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        doAnswer(i -> { after.set(true); return null; }).when(repository)
                .insert(99L, "BRAND_OK", "Created brand", null, 0);
        expect(() -> service.create(createCommand), ErrorCode.ACCESS_DENIED);
        verify(repository).insert(99L, "BRAND_OK", "Created brand", null, 0);
    }

    @Test void createActorMismatchIsDeniedBeforeInsert() {
        expect(() -> service.create(new CreateBrandCommand("BRAND_OK", "Created brand", null, 0, 8)),
                ErrorCode.ACCESS_DENIED);
        verify(repository, never()).insert(anyLong(), anyString(), anyString(), nullable(String.class), anyInt());
        verify(ids, never()).nextId();
    }

    @Test void createAuthorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.create(createCommand)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(repository, never()).insert(anyLong(), anyString(), anyString(), nullable(String.class), anyInt());
    }

    @Test void duplicateCodeThenCurrentGrantRevocationIsDeniedNotConflict() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.existsCode("BRAND_OK", 99L)).thenAnswer(i -> { after.set(true); return true; });
        expect(() -> service.create(createCommand), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).insert(anyLong(), anyString(), anyString(), nullable(String.class), anyInt());
    }

    @Test void duplicateCodeWhenStillAuthorizedIsConflict() {
        when(repository.existsCode("BRAND_OK", 99L)).thenReturn(true);
        expect(() -> service.create(createCommand), ErrorCode.STATE_CONFLICT);
        verify(repository, never()).insert(anyLong(), anyString(), anyString(), nullable(String.class), anyInt());
    }

    @Test void missingStatusVersionIsRejectedBeforeAuthorization() {
        expect(() -> service.updateStatus(9, new UpdateBrandStatusCommand(false, null, 7)),
                ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
        verify(repository, never()).findForUpdate(anyLong());
    }

    @Test void statusThenCurrentGrantRevocationWithholdsTheWrite() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.updateStatus(9, "DISABLED", 1)).thenAnswer(i -> { after.set(true); return true; });
        expect(() -> service.updateStatus(9, statusCommand), ErrorCode.ACCESS_DENIED);
        verify(repository).updateStatus(9, "DISABLED", 1);
    }

    @Test void missingStatusBrandThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(repository.findForUpdate(9)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        expect(() -> service.updateStatus(9, statusCommand), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong());
    }

    @Test void missingStatusBrandWhenStillAuthorizedIsNotFound() {
        when(repository.findForUpdate(9)).thenReturn(Optional.empty());
        expect(() -> service.updateStatus(9, statusCommand), ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test void onSaleDisableThenCurrentGrantRevocationIsDeniedNotRuleViolation() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.hasOnSaleProduct(9)).thenAnswer(i -> { after.set(true); return true; });
        expect(() -> service.updateStatus(9, statusCommand), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong());
    }

    @Test void statusActorMismatchIsDeniedBeforeFind() {
        expect(() -> service.updateStatus(9, new UpdateBrandStatusCommand(false, 1L, 8)),
                ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findForUpdate(anyLong());
    }

    @Test void statusAuthorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.updateStatus(9, statusCommand)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(repository, never()).findForUpdate(anyLong());
    }

    @Test void negativeDeleteVersionIsRejectedBeforeAuthorization() {
        expect(() -> service.delete(9, -1, 7), ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
        verify(repository, never()).findForUpdate(anyLong());
    }

    @Test void deleteThenCurrentGrantRevocationWithholdsTheRow() {
        when(repository.findForUpdate(9)).thenReturn(Optional.of(disabled));
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.softDelete(9, 1)).thenAnswer(i -> { after.set(true); return true; });
        expect(() -> service.delete(9, 1, 7), ErrorCode.ACCESS_DENIED);
        verify(repository).softDelete(9, 1);
    }

    @Test void missingDeleteBrandThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(repository.findForUpdate(9)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        expect(() -> service.delete(9, 1, 7), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).softDelete(anyLong(), anyLong());
    }

    @Test void enabledDeleteThenCurrentGrantRevocationIsDeniedNotRuleViolation() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findForUpdate(9)).thenAnswer(i -> { after.set(true); return Optional.of(current); });
        expect(() -> service.delete(9, 1, 7), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).softDelete(anyLong(), anyLong());
    }

    @Test void referencedDeleteThenCurrentGrantRevocationIsDeniedNotRuleViolation() {
        when(repository.findForUpdate(9)).thenReturn(Optional.of(disabled));
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.hasProductReference(9)).thenAnswer(i -> { after.set(true); return true; });
        expect(() -> service.delete(9, 1, 7), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).softDelete(anyLong(), anyLong());
    }

    @Test void deleteActorMismatchIsDeniedBeforeFind() {
        expect(() -> service.delete(9, 1, 8), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findForUpdate(anyLong());
    }

    @Test void deleteAuthorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.delete(9, 1, 7)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(repository, never()).findForUpdate(anyLong());
    }

    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
