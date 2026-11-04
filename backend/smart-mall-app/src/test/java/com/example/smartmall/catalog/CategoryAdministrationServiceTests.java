package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.catalog.application.CategoryAdministrationService;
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
import org.springframework.dao.DataAccessResourceFailureException;

class CategoryAdministrationServiceTests {
    final CategoryRepository repository = mock(CategoryRepository.class);
    final ProductAdministrationRepository reads = mock(ProductAdministrationRepository.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final CategoryAdministrationService service = new CategoryAdministrationService(
            repository, reads, principals);
    final ManagedCategory row = new ManagedCategory(99, null, "CAT_OK", "Name", 1, 0, true, 0, 1);

    @BeforeEach void setup() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(reads.mayManage(7)).thenReturn(true);
        when(repository.findAllManaged()).thenReturn(List.of(row));
    }

    @Test void listUsesShortReadCommittedReadTransaction() throws Exception {
        var transaction = com.example.smartmall.catalog.application.CategoryAdministrationService.class.getMethod("list")
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isTrue();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    @Test void listThenCurrentGrantRevocationWithholdsRows() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findAllManaged()).thenAnswer(i -> {
            after.set(true);
            return List.of(row);
        });
        expect(() -> service.list(), ErrorCode.ACCESS_DENIED);
        verify(repository).findAllManaged();
    }

    @Test void missingPrincipalIsUnauthorizedBeforeFind() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> service.list(), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).findAllManaged();
        verify(reads, never()).mayManage(anyLong());
    }

    @Test void missingGrantIsDeniedBeforeFind() {
        when(reads.mayManage(7)).thenReturn(false);
        expect(() -> service.list(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findAllManaged();
    }

    @Test void listAuthorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.list()).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(repository, never()).findAllManaged();
    }

    @Test void findDatabaseFailureIsSanitized() {
        when(repository.findAllManaged()).thenThrow(new DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.list()).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
    }

    @Test void identityChangeOnRecheckIsDenied() {
        when(repository.findAllManaged()).thenAnswer(i -> {
            when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(8, Set.of(), Set.of())));
            when(reads.mayManage(8)).thenReturn(true);
            return List.of(row);
        });
        expect(() -> service.list(), ErrorCode.ACCESS_DENIED);
        verify(repository).findAllManaged();
    }

    @Test void successfulListRechecksCurrentGrant() {
        assertThat(service.list()).containsExactly(row);
        verify(reads, times(2)).mayManage(7);
    }

    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
