package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.catalog.application.AttributeAdministrationService;
import com.example.smartmall.catalog.domain.AttributeRepository;
import com.example.smartmall.catalog.domain.ManagedAttribute;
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

class AttributeAdministrationServiceTests {
    final AttributeRepository repository = mock(AttributeRepository.class);
    final ProductAdministrationRepository reads = mock(ProductAdministrationRepository.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final AttributeAdministrationService service = new AttributeAdministrationService(
            repository, reads, principals);
    final ManagedAttribute row = new ManagedAttribute(99, "ATTR_OK", "Name", "TEXT", null, null, true);

    @BeforeEach void setup() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(reads.mayManage(7)).thenReturn(true);
        when(repository.findAllManaged()).thenReturn(List.of(row));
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
