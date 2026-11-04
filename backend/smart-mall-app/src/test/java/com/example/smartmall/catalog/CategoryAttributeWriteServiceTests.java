package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.catalog.application.CategoryAttributeWriteService;
import com.example.smartmall.catalog.application.CreateCategoryAttributeCommand;
import com.example.smartmall.catalog.domain.CategoryAttributeRepository;
import com.example.smartmall.catalog.domain.ManagedCategoryAttribute;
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

class CategoryAttributeWriteServiceTests {
    final CategoryAttributeRepository repository = mock(CategoryAttributeRepository.class);
    final ProductAdministrationRepository reads = mock(ProductAdministrationRepository.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final CategoryAttributeWriteService service = new CategoryAttributeWriteService(
            repository, reads, principals);
    final CreateCategoryAttributeCommand command = new CreateCategoryAttributeCommand(
            11, 22, false, false, 0, 7);
    final ManagedCategoryAttribute created = new ManagedCategoryAttribute(
            22, "ATTR_OK", "Name", "TEXT", null, null, false, false, 0);

    @BeforeEach void setup() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(reads.mayManage(7)).thenReturn(true);
        when(repository.existsActiveCategory(11)).thenReturn(true);
        when(repository.existsAttribute(22)).thenReturn(true);
        when(repository.existsBinding(11, 22)).thenReturn(false);
        when(repository.findManagedByCategoryAndAttribute(11, 22)).thenReturn(Optional.of(created));
    }

    @Test void createUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = com.example.smartmall.catalog.application.CategoryAttributeWriteService.class.getMethod("create", com.example.smartmall.catalog.application.CreateCategoryAttributeCommand.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(10);
    }

    @Test void invalidSortOrderIsRejectedBeforeAuthorization() {
        expect(() -> service.create(new CreateCategoryAttributeCommand(
                11, 22, false, false, -1, 7)), ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
        verify(repository, never()).insertBinding(anyLong(), anyLong(), anyBoolean(), anyBoolean(), anyInt());
    }

    @Test void missingCategoryThenCurrentGrantRevocationIsDeniedNotFound() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.existsActiveCategory(11)).thenAnswer(i -> { after.set(true); return false; });
        expect(() -> service.create(command), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).insertBinding(anyLong(), anyLong(), anyBoolean(), anyBoolean(), anyInt());
    }

    @Test void missingAttributeThenCurrentGrantRevocationIsDeniedNotFound() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.existsAttribute(22)).thenAnswer(i -> { after.set(true); return false; });
        expect(() -> service.create(command), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).insertBinding(anyLong(), anyLong(), anyBoolean(), anyBoolean(), anyInt());
    }

    @Test void createThenCurrentGrantRevocationWithholdsTheRow() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        doAnswer(i -> { after.set(true); return null; }).when(repository)
                .insertBinding(11, 22, false, false, 0);
        expect(() -> service.create(command), ErrorCode.ACCESS_DENIED);
        verify(repository).insertBinding(11, 22, false, false, 0);
    }

    @Test void duplicateBindingThenCurrentGrantRevocationIsDeniedNotConflict() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.existsBinding(11, 22)).thenAnswer(i -> { after.set(true); return true; });
        expect(() -> service.create(command), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).insertBinding(anyLong(), anyLong(), anyBoolean(), anyBoolean(), anyInt());
    }

    @Test void createActorMismatchIsDeniedBeforeExists() {
        expect(() -> service.create(new CreateCategoryAttributeCommand(
                11, 22, false, false, 0, 8)), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).existsActiveCategory(anyLong());
    }

    @Test void createAuthorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.create(command)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(repository, never()).insertBinding(anyLong(), anyLong(), anyBoolean(), anyBoolean(), anyInt());
    }

    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
