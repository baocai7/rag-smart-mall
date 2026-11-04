package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.catalog.application.CategoryWriteService;
import com.example.smartmall.catalog.application.UpdateCategoryStatusCommand;
import com.example.smartmall.catalog.domain.CategoryIdGenerator;
import com.example.smartmall.catalog.domain.CategoryRecord;
import com.example.smartmall.catalog.domain.CategoryRepository;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class CategoryEnableMissingAncestorAuthorityServiceTests {
    static final UpdateCategoryStatusCommand COMMAND = new UpdateCategoryStatusCommand(true, 1L, 7);
    static final CategoryRecord CHILD = new CategoryRecord(
            9, 8L, "CHILD", "Child category", 2, "/8/", 0, "DISABLED", 1);
    final CategoryRepository repository = mock(CategoryRepository.class);
    final CategoryIdGenerator ids = mock(CategoryIdGenerator.class);
    final ProductAdministrationRepository reads = mock(ProductAdministrationRepository.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final CategoryWriteService service = new CategoryWriteService(repository, ids, reads, principals);

    void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("PLATFORM_ADMIN"), Set.of("catalog:manage"))));
        when(reads.mayManage(7)).thenReturn(true);
        when(repository.findForUpdate(9)).thenReturn(Optional.of(CHILD));
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }

    @Test void enableUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = com.example.smartmall.catalog.application.CategoryWriteService.class.getMethod("updateStatus", long.class, com.example.smartmall.catalog.application.UpdateCategoryStatusCommand.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(10);
    }

    @Test void missingPrincipalIsUnauthorizedBeforeLookup() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> service.updateStatus(9, COMMAND), ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(repository, ids);
    }

    @Test void forgedPermissionsCannotReplaceFreshDatabaseGrant() {
        actor();
        when(reads.mayManage(7)).thenReturn(false);
        expect(() -> service.updateStatus(9, COMMAND), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findForUpdate(anyLong());
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong());
    }

    @Test void missingVersionIsRejectedBeforeAuthorize() {
        expect(() -> service.updateStatus(9, new UpdateCategoryStatusCommand(true, null, 7)),
                ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(principals, reads, repository, ids);
    }

    @Test void missingAncestorStillGrantedIsNotFound() {
        actor();
        when(repository.findForUpdate(8)).thenReturn(Optional.empty());
        expect(() -> service.updateStatus(9, COMMAND), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong());
    }

    @Test void missingAncestorThenCurrentGrantRevocationIsDeniedNotFound() {
        actor();
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findForUpdate(8)).thenAnswer(i -> {
            after.set(true);
            return Optional.empty();
        });
        expect(() -> service.updateStatus(9, COMMAND), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong());
    }

    @Test void missingAncestorThenIdentityChangeIsDeniedNotFound() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("PLATFORM_ADMIN"), Set.of("catalog:manage"))));
        when(reads.mayManage(anyLong())).thenReturn(true);
        when(repository.findForUpdate(9)).thenReturn(Optional.of(CHILD));
        when(repository.findForUpdate(8)).thenAnswer(i -> {
            id.set(8);
            return Optional.empty();
        });
        expect(() -> service.updateStatus(9, COMMAND), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong());
    }

    @Test void actorMismatchIsDeniedBeforeLookup() {
        actor();
        expect(() -> service.updateStatus(9, new UpdateCategoryStatusCommand(true, 1L, 8)),
                ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findForUpdate(anyLong());
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong());
    }
}
