package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;
import com.example.smartmall.admin.application.*;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

class DashboardHealthServiceTests {
    final AdminHealthSnapshotPort port=mock(AdminHealthSnapshotPort.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final Clock clock=Clock.fixed(Instant.parse("2026-10-24T14:00:00Z"),ZoneOffset.UTC);
    final DashboardHealthService service=new DashboardHealthService(port,clock,principals);
    final CurrentPrincipal admin=new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("health:read"));
    Map<String,AdminHealthSnapshotPort.ModelSnapshot> models() { return Map.of("chat",new AdminHealthSnapshotPort.ModelSnapshot("CONFIGURED","private-model",null),"embedding",new AdminHealthSnapshotPort.ModelSnapshot("CONFIGURED","private-model",768)); }

    @BeforeEach
    void setUp() {
        when(principals.current()).thenReturn(Optional.of(admin));
        when(port.mayRead(7)).thenReturn(true);
    }

    @Test void bothDatabaseRoleAndPermissionAreRequiredBeforeAnyProbe() {
        assertThatThrownBy(()->service.read(null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->service.read(new CurrentPrincipal(7,Set.of("CUSTOMER_SERVICE"),Set.of("health:read")))).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->service.read(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of()))).isInstanceOf(ApiException.class);
        verifyNoInteractions(port);
        verifyNoInteractions(principals);
    }
    @Test void onlyFixedStatusesAreExposedAndModelsAreNeverMarkedHealthy() {
        when(port.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot("UP",Map.of("db","UP","redis","UP","elasticsearch","UP","minio","UP","secret-provider-url","private-detail"),models()));
        var result=service.read(admin);assertThat(result.status()).isEqualTo("UP");assertThat(result.degraded()).isFalse();
        assertThat(result.checkedAt()).isEqualTo(clock.instant());assertThat(result.infrastructure()).hasSize(4);
        assertThat(result.models().values()).allMatch(m->m.probeStatus().equals("NOT_PROBED"));
        assertThat(result.toString()).doesNotContain("private","secret-provider-url","768");verify(port,never()).taskSnapshot();
    }
    @Test void missingDisabledOrUnrecognizedIndicatorsRemainUnknown() {
        when(port.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot("UP",Map.of("db","UP","redis","private-exception"),null));
        var result=service.read(admin);assertThat(result.status()).isEqualTo("UNKNOWN");assertThat(result.degraded()).isTrue();
        assertThat(result.infrastructure()).containsEntry("redis","UNKNOWN").containsEntry("search","UNKNOWN").containsEntry("objectStorage","UNKNOWN");
        assertThat(result.models().get("chat").configuration()).isEqualTo("UNKNOWN");assertThat(result.toString()).doesNotContain("private-exception");
    }
    @Test void aggregateAndIndividualFailuresCannotBeHiddenByOtherUpComponents() {
        when(port.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot("UP",Map.of("db","UP","redis","DOWN"),models()));
        assertThat(service.read(admin).status()).isEqualTo("DOWN");
        when(port.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot("OUT_OF_SERVICE",Map.of(),models()));
        assertThat(service.read(admin).status()).isEqualTo("OUT_OF_SERVICE");
    }
    @Test void snapshotFailureOrNullProducesUnavailableInsteadOfHealthyOrZero() {
        when(port.snapshot()).thenThrow(new IllegalStateException("private-key synthetic-upstream-body"));
        var failure=service.read(admin);assertThat(failure.status()).isEqualTo("UNAVAILABLE");assertThat(failure.errorCode()).isEqualTo("ERR-009");
        assertThat(failure.infrastructure().values()).containsOnly("UNAVAILABLE");assertThat(failure.toString()).doesNotContain("private-key","synthetic-upstream-body");
        doReturn(null).when(port).snapshot();assertThat(service.read(admin).status()).isEqualTo("UNAVAILABLE");
    }
    @Test void modelConfigurationDoesNotClaimRuntimeProviderVerification() {
        var configured=new AdminHealthSnapshotPort.ModelSnapshot("NOT_CONFIGURED","synthetic-secret-model",null);
        when(port.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot("UP",Map.of("db","UP","redis","UP","elasticsearch","UP","minio","UP"),Map.of("chat",configured)));
        var result=service.read(admin);assertThat(result.status()).isEqualTo("UP");assertThat(result.degraded()).isTrue();
        assertThat(result.models().get("chat").configuration()).isEqualTo("NOT_CONFIGURED");
        assertThat(result.models().get("embedding").probeStatus()).isEqualTo("NOT_PROBED");
    }

    @Test void currentDatabaseRevocationStopsHealthBeforeSnapshot() {
        when(port.mayRead(7)).thenReturn(false);
        assertCode(() -> service.read(admin), ErrorCode.ACCESS_DENIED);
        verify(port, never()).snapshot();
    }

    @Test void snapshotThenCurrentGrantRevocationWithholdsHealth() {
        var after = new AtomicBoolean();
        when(port.mayRead(7)).thenAnswer(i -> !after.get());
        when(port.snapshot()).thenAnswer(i -> {
            after.set(true);
            return new AdminHealthSnapshotPort.AdminHealthSnapshot("UP", Map.of("db","UP","redis","UP","elasticsearch","UP","minio","UP"), models());
        });
        assertCode(() -> service.read(admin), ErrorCode.ACCESS_DENIED);
        verify(port).snapshot();
    }

    @Test void snapshotThenIdentityChangeWithholdsHealth() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of("PLATFORM_ADMIN"), Set.of("health:read"))));
        when(port.mayRead(anyLong())).thenReturn(true);
        when(port.snapshot()).thenAnswer(i -> {
            id.set(8);
            return new AdminHealthSnapshotPort.AdminHealthSnapshot("UP", Map.of("db","UP"), models());
        });
        assertCode(() -> service.read(admin), ErrorCode.ACCESS_DENIED);
    }

    @Test void currentAuthorizationDependencyFailureIsUnavailable() {
        when(port.mayRead(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));
        assertCode(() -> service.read(admin), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(port, never()).snapshot();
    }

    @Test void snapshotThenAuthorizationDependencyFailureIsUnavailable() {
        when(port.mayRead(7)).thenReturn(true)
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        when(port.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot("UP", Map.of("db","UP"), models()));
        assertCode(() -> service.read(admin), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(port).snapshot();
    }

    @Test void absentAuthenticationDuringCurrentCheckStopsHealthBeforeSnapshot() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(() -> service.read(admin), ErrorCode.UNAUTHORIZED);
        verify(port, never()).snapshot();
    }

    @Test void actorIdentityMismatchStopsHealthBeforeSnapshot() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(8, Set.of("PLATFORM_ADMIN"), Set.of("health:read"))));
        when(port.mayRead(anyLong())).thenReturn(true);
        assertCode(() -> service.read(admin), ErrorCode.ACCESS_DENIED);
        verify(port, never()).snapshot();
    }

    private void assertCode(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }
}
