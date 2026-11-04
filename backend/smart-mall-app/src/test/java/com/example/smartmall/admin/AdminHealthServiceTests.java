package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.admin.application.AdminHealthService;
import com.example.smartmall.admin.application.AdminHealthSnapshotPort;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

class AdminHealthServiceTests {
    private final AdminHealthSnapshotPort port = mock(AdminHealthSnapshotPort.class);
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    private final AdminHealthService service = new AdminHealthService(port, principals);

    @BeforeEach
    void setUp() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(port.mayRead(7)).thenReturn(true);
        when(port.snapshot()).thenReturn(snapshot());
        when(port.taskSnapshot()).thenReturn(new AdminHealthSnapshotPort.AdminTaskSnapshot(List.of(), List.of()));
    }

    @Test
    void absentAuthenticationStopsHealthBeforeSnapshot() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(ErrorCode.UNAUTHORIZED);
        verify(port, never()).snapshot();
        verify(port, never()).taskSnapshot();
    }

    @Test
    void currentDatabaseRevocationStopsHealthBeforeSnapshot() {
        when(port.mayRead(7)).thenReturn(false);
        assertCode(ErrorCode.ACCESS_DENIED);
        verify(port, never()).snapshot();
        verify(port, never()).taskSnapshot();
    }

    @Test
    void snapshotThenCurrentGrantRevocationWithholdsHealth() {
        var after = new AtomicBoolean();
        when(port.mayRead(7)).thenAnswer(i -> !after.get());
        when(port.snapshot()).thenAnswer(i -> {
            after.set(true);
            return snapshot();
        });
        assertCode(ErrorCode.ACCESS_DENIED);
        verify(port).snapshot();
    }

    @Test
    void taskSnapshotThenCurrentGrantRevocationWithholdsHealth() {
        var after = new AtomicBoolean();
        when(port.mayRead(7)).thenAnswer(i -> !after.get());
        when(port.taskSnapshot()).thenAnswer(i -> {
            after.set(true);
            return new AdminHealthSnapshotPort.AdminTaskSnapshot(List.of(), List.of());
        });
        assertCode(ErrorCode.ACCESS_DENIED);
        verify(port).taskSnapshot();
    }

    @Test
    void healthReadThenIdentityChangeWithholdsHealth() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        when(port.mayRead(anyLong())).thenReturn(true);
        when(port.taskSnapshot()).thenAnswer(i -> {
            id.set(8);
            return new AdminHealthSnapshotPort.AdminTaskSnapshot(List.of(), List.of());
        });
        assertCode(ErrorCode.ACCESS_DENIED);
    }

    @Test
    void healthReadThenAuthorizationDependencyFailureIsUnavailable() {
        when(port.mayRead(7)).thenReturn(true)
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        assertCode(ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(port).taskSnapshot();
    }

    @Test
    void missingTaskSnapshotIsEmptyAfterCurrentAuthorization() {
        when(port.taskSnapshot()).thenReturn(null);
        var bundle = service.read();
        assertThat(bundle.snapshot().status()).isEqualTo("UP");
        assertThat(bundle.tasks().queues()).isEmpty();
        assertThat(bundle.tasks().failedTasks()).isEmpty();
    }

    private AdminHealthSnapshotPort.AdminHealthSnapshot snapshot() {
        return new AdminHealthSnapshotPort.AdminHealthSnapshot(
                "UP", Map.of("application", "UP"), Map.of());
    }

    private void assertCode(ErrorCode code) {
        assertThatThrownBy(service::read).isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }
}
