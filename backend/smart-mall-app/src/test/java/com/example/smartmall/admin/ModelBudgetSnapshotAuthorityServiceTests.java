package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.admin.application.ModelBudgetSnapshotService;
import com.example.smartmall.admin.domain.ModelBudgetSettingsRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.model.ModelCallBudgetSnapshot;
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

class ModelBudgetSnapshotAuthorityServiceTests {
    static final ModelCallBudgetSnapshot SNAPSHOT = new ModelCallBudgetSnapshot(
            2, 1, 3, 0, Instant.parse("2026-11-02T12:00:00Z"));
    final ModelCallBudgetStatusPort status = mock(ModelCallBudgetStatusPort.class);
    final ModelBudgetSettingsRepository repository = mock(ModelBudgetSettingsRepository.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final ModelBudgetSnapshotService service = new ModelBudgetSnapshotService(status, repository, principals);

    void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("PLATFORM_ADMIN"), Set.of("config:manage"))));
        when(repository.mayManage(7)).thenReturn(true);
        when(status.snapshot()).thenReturn(SNAPSHOT);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }

    @Test void missingPrincipalIsUnauthorizedBeforeSnapshot() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(service::read, ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(status, repository);
    }

    @Test void forgedPermissionsCannotReplaceFreshDatabaseGrant() {
        actor();
        when(repository.mayManage(7)).thenReturn(false);
        expect(service::read, ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(status);
    }

    @Test void stillGrantedSnapshotSucceeds() {
        actor();
        assertThat(service.read()).isEqualTo(SNAPSHOT);
        verify(status).snapshot();
        verify(repository, org.mockito.Mockito.atLeast(2)).mayManage(7);
    }

    @Test void snapshotThenCurrentGrantRevocationIsDenied() {
        actor();
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(status.snapshot()).thenAnswer(i -> {
            after.set(true);
            return SNAPSHOT;
        });
        expect(service::read, ErrorCode.ACCESS_DENIED);
    }

    @Test void snapshotThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("PLATFORM_ADMIN"), Set.of("config:manage"))));
        when(repository.mayManage(anyLong())).thenReturn(true);
        when(status.snapshot()).thenAnswer(i -> {
            id.set(8);
            return SNAPSHOT;
        });
        expect(service::read, ErrorCode.ACCESS_DENIED);
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        actor();
        when(repository.mayManage(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(service::read, ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(status, never()).snapshot();
    }

    @Test void snapshotDatabaseFailureIsUnavailable() {
        actor();
        when(status.snapshot()).thenThrow(new QueryTimeoutException("synthetic"));
        expect(service::read, ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
}
