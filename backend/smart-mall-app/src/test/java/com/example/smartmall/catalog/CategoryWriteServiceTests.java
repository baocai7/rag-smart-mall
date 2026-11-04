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

import com.example.smartmall.catalog.application.CategoryWriteService;
import com.example.smartmall.catalog.application.CreateCategoryCommand;
import com.example.smartmall.catalog.application.UpdateCategoryCommand;
import com.example.smartmall.catalog.application.UpdateCategoryStatusCommand;
import com.example.smartmall.catalog.domain.CategoryIdGenerator;
import com.example.smartmall.catalog.domain.CategoryRecord;
import com.example.smartmall.catalog.domain.CategoryRepository;
import com.example.smartmall.catalog.domain.ManagedCategory;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CategoryWriteServiceTests {
    final CategoryRepository repository = mock(CategoryRepository.class);
    final CategoryIdGenerator ids = mock(CategoryIdGenerator.class);
    final ProductAdministrationRepository reads = mock(ProductAdministrationRepository.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final CategoryWriteService service = new CategoryWriteService(repository, ids, reads, principals);
    final UpdateCategoryCommand command = new UpdateCategoryCommand(
            "Updated category", false, null, null, 1L, 7);
    final CreateCategoryCommand createCommand = new CreateCategoryCommand("CAT_OK", "Created category", null, 0, 7);
    final UpdateCategoryStatusCommand statusCommand = new UpdateCategoryStatusCommand(false, 1L, 7);
    final CategoryRecord current = new CategoryRecord(9, null, "CODE", "Old category", 1, "/", 1, "ENABLED", 1);
    final CategoryRecord disabled = new CategoryRecord(9, null, "CODE", "Old category", 1, "/", 1, "DISABLED", 1);
    final ManagedCategory managed = new ManagedCategory(9, null, "CODE", "Updated category", 1, 1, true, 0, 2);
    final ManagedCategory created = new ManagedCategory(99, null, "CAT_OK", "Created category", 1, 0, false, 0, 0);

    @BeforeEach void setup() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(reads.mayManage(7)).thenReturn(true);
        when(repository.findForUpdate(9)).thenReturn(Optional.of(current));
        when(repository.update(9, null, "Updated category", 1, "/", 1, 1)).thenReturn(true);
        when(repository.findManagedById(9)).thenReturn(Optional.of(managed));
        when(ids.nextId()).thenReturn(99L);
        when(repository.existsCode(anyString(), anyLong())).thenReturn(false);
        when(repository.findManagedById(99)).thenReturn(Optional.of(created));
        when(repository.findSubtreeForUpdate(anyString())).thenReturn(List.of());
        when(repository.updateStatus(9, "DISABLED", 1)).thenReturn(true);
        when(repository.hasActiveChild(9)).thenReturn(false);
        when(repository.hasActiveProduct(9)).thenReturn(false);
        when(repository.softDelete(9, 1)).thenReturn(true);
    }

    @Test void createUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = CategoryWriteService.class.getMethod("create", CreateCategoryCommand.class)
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
        var transaction = CategoryWriteService.class.getMethod("update", long.class, UpdateCategoryCommand.class)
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
        var transaction = CategoryWriteService.class.getMethod("updateStatus", long.class, UpdateCategoryStatusCommand.class)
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
        var transaction = CategoryWriteService.class.getMethod("delete", long.class, long.class, long.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(10);
    }

    @Test void missingCategoryThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(repository.findForUpdate(9)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        expect(() -> service.update(9, command), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).update(anyLong(), nullable(Long.class), anyString(), anyInt(),
                anyString(), anyInt(), anyLong());
    }

    @Test void missingParentThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findForUpdate(8)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        expect(() -> service.update(9, new UpdateCategoryCommand(null, true, "8", null, 1L, 7)),
                ErrorCode.ACCESS_DENIED);
        verify(repository, never()).update(anyLong(), nullable(Long.class), anyString(), anyInt(),
                anyString(), anyInt(), anyLong());
    }

    @Test void updateThenCurrentGrantRevocationWithholdsTheWrite() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.update(9, null, "Updated category", 1, "/", 1, 1))
                .thenAnswer(i -> { after.set(true); return true; });
        expect(() -> service.update(9, command), ErrorCode.ACCESS_DENIED);
        verify(repository).update(9, null, "Updated category", 1, "/", 1, 1);
    }

    @Test void invalidNameIsRejectedBeforeAuthorization() {
        expect(() -> service.update(9, new UpdateCategoryCommand("", false, null, null, 1L, 7)),
                ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
        verify(repository, never()).findForUpdate(anyLong());
    }

    @Test void missingVersionIsRejectedBeforeAuthorization() {
        expect(() -> service.update(9, new UpdateCategoryCommand("Updated category", false, null, null, null, 7)),
                ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
    }

    @Test void actorMismatchIsDeniedBeforeFind() {
        expect(() -> service.update(9, new UpdateCategoryCommand("Updated category", false, null, null, 1L, 8)),
                ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findForUpdate(anyLong());
    }

    @Test void authorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.update(9, command)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
    }

    @Test void invalidCreateCodeIsRejectedBeforeAuthorization() {
        expect(() -> service.create(new CreateCategoryCommand("???", "Created category", null, 0, 7)),
                ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
        verify(repository, never()).insert(anyLong(), nullable(Long.class), anyString(), anyString(),
                anyInt(), anyString(), anyInt());
    }

    @Test void invalidCreateNameIsRejectedBeforeAuthorization() {
        expect(() -> service.create(new CreateCategoryCommand("CAT_OK", "", null, 0, 7)),
                ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
        verify(repository, never()).insert(anyLong(), nullable(Long.class), anyString(), anyString(),
                anyInt(), anyString(), anyInt());
    }

    @Test void createThenCurrentGrantRevocationWithholdsTheRow() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        doAnswer(i -> { after.set(true); return null; }).when(repository)
                .insert(99L, null, "CAT_OK", "Created category", 1, "/", 0);
        expect(() -> service.create(createCommand), ErrorCode.ACCESS_DENIED);
        verify(repository).insert(99L, null, "CAT_OK", "Created category", 1, "/", 0);
    }

    @Test void missingCreateParentThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findForUpdate(8)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        expect(() -> service.create(new CreateCategoryCommand("CAT_OK", "Created category", "8", 0, 7)),
                ErrorCode.ACCESS_DENIED);
        verify(repository, never()).insert(anyLong(), nullable(Long.class), anyString(), anyString(),
                anyInt(), anyString(), anyInt());
    }

    @Test void duplicateCodeThenCurrentGrantRevocationIsDeniedNotConflict() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.existsCode("CAT_OK", 99L)).thenAnswer(i -> { after.set(true); return true; });
        expect(() -> service.create(createCommand), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).insert(anyLong(), nullable(Long.class), anyString(), anyString(),
                anyInt(), anyString(), anyInt());
    }

    @Test void createActorMismatchIsDeniedBeforeInsert() {
        expect(() -> service.create(new CreateCategoryCommand("CAT_OK", "Created category", null, 0, 8)),
                ErrorCode.ACCESS_DENIED);
        verify(ids, never()).nextId();
        verify(repository, never()).insert(anyLong(), nullable(Long.class), anyString(), anyString(),
                anyInt(), anyString(), anyInt());
    }

    @Test void createAuthorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.create(createCommand)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(repository, never()).insert(anyLong(), nullable(Long.class), anyString(), anyString(),
                anyInt(), anyString(), anyInt());
    }

    @Test void missingStatusVersionIsRejectedBeforeAuthorization() {
        expect(() -> service.updateStatus(9, new UpdateCategoryStatusCommand(false, null, 7)),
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

    @Test void missingStatusCategoryThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(repository.findForUpdate(9)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        expect(() -> service.updateStatus(9, statusCommand), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong());
    }

    @Test void missingStatusCategoryWhenStillAuthorizedIsNotFound() {
        when(repository.findForUpdate(9)).thenReturn(Optional.empty());
        expect(() -> service.updateStatus(9, statusCommand), ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test void enabledDescendantDisableThenCurrentGrantRevocationIsDeniedNotRuleViolation() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findSubtreeForUpdate("/9/")).thenAnswer(i -> {
            after.set(true);
            return List.of(new CategoryRecord(10, 9L, "CHILD", "Child", 2, "/9/", 0, "ENABLED", 1));
        });
        expect(() -> service.updateStatus(9, statusCommand), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong());
    }

    @Test void statusActorMismatchIsDeniedBeforeFind() {
        expect(() -> service.updateStatus(9, new UpdateCategoryStatusCommand(false, 1L, 8)),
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

    @Test void missingDeleteCategoryThenCurrentGrantRevocationIsDeniedNotNotFound() {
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
        when(repository.hasActiveProduct(9)).thenAnswer(i -> { after.set(true); return true; });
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
