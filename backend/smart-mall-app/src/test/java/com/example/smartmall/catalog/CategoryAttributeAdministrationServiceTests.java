package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.catalog.application.CategoryAttributeAdministrationService;
import com.example.smartmall.catalog.domain.CategoryAttributeRepository;
import com.example.smartmall.catalog.domain.ManagedCategoryAttribute;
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
import org.springframework.dao.DataAccessResourceFailureException;

class CategoryAttributeAdministrationServiceTests {
    final CategoryAttributeRepository repository = mock(CategoryAttributeRepository.class);
    final ProductAdministrationRepository reads = mock(ProductAdministrationRepository.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final CategoryAttributeAdministrationService service = new CategoryAttributeAdministrationService(
            repository, reads, principals);
    final ManagedCategoryAttribute row = new ManagedCategoryAttribute(
            22, "ATTR_OK", "Name", "TEXT", null, null, false, false, 0);

    @BeforeEach void setup() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(reads.mayManage(7)).thenReturn(true);
        when(repository.existsActiveCategory(11)).thenReturn(true);
        when(repository.findManagedByCategory(11)).thenReturn(List.of(row));
    }

    @Test void listUsesShortReadCommittedReadTransaction() throws Exception {
        var transaction = com.example.smartmall.catalog.application.CategoryAttributeAdministrationService.class.getMethod("list", long.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isTrue();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    @Test void missingCategoryThenCurrentGrantRevocationIsDeniedNotFound() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.existsActiveCategory(11)).thenAnswer(i -> { after.set(true); return false; });
        expect(() -> service.list(11), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findManagedByCategory(anyLong());
    }

    @Test void listThenCurrentGrantRevocationWithholdsRows() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findManagedByCategory(11)).thenAnswer(i -> {
            after.set(true);
            return List.of(row);
        });
        expect(() -> service.list(11), ErrorCode.ACCESS_DENIED);
        verify(repository).findManagedByCategory(11);
    }

    @Test void missingPrincipalIsUnauthorizedBeforeFind() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> service.list(11), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).existsActiveCategory(anyLong());
        verify(reads, never()).mayManage(anyLong());
    }

    @Test void missingGrantIsDeniedBeforeExists() {
        when(reads.mayManage(7)).thenReturn(false);
        expect(() -> service.list(11), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).existsActiveCategory(anyLong());
    }

    @Test void listAuthorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.list(11)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(repository, never()).findManagedByCategory(anyLong());
    }

    @Test void findDatabaseFailureIsSanitized() {
        when(repository.findManagedByCategory(11)).thenThrow(new DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.list(11)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
    }

    @Test void identityChangeOnRecheckIsDenied() {
        when(repository.findManagedByCategory(11)).thenAnswer(i -> {
            when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(8, Set.of(), Set.of())));
            when(reads.mayManage(8)).thenReturn(true);
            return List.of(row);
        });
        expect(() -> service.list(11), ErrorCode.ACCESS_DENIED);
        verify(repository).findManagedByCategory(11);
    }

    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
