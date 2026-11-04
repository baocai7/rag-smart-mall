package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import com.example.smartmall.admin.application.DashboardService;
import com.example.smartmall.admin.domain.DashboardMetric;
import com.example.smartmall.admin.domain.DashboardRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

class DashboardServiceTests {
    final DashboardRepository repository = mock(DashboardRepository.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final DashboardService service = new DashboardService(repository, principals);
    final CurrentPrincipal product = new CurrentPrincipal(7, Set.of("PRODUCT_OPERATOR"), Set.of("catalog:manage"));
    final CurrentPrincipal support = new CurrentPrincipal(7, Set.of("CUSTOMER_SERVICE"), Set.of("cs-conversation:read"));
    final CurrentPrincipal combined = new CurrentPrincipal(7, Set.of("PLATFORM_ADMIN", "FULFILLMENT_OPERATOR"),
            Set.of("fulfillment:manage", "health:read"));

    @BeforeEach
    void setUp() {
        when(principals.current()).thenReturn(Optional.of(product));
        when(repository.mayRead(eq(7L), anySet())).thenReturn(true);
    }

    @Test
    void requiresBothWorkRoleAndPermissionAndOmitsForeignRepositoryResults() {
        var allowed = Set.of(DashboardMetric.CATALOG_REVIEW);
        when(repository.counts(allowed, 7, false)).thenReturn(Map.of(DashboardMetric.CATALOG_REVIEW, 2L,
                DashboardMetric.PLATFORM_ALERTS, 99L));
        var result = service.read(product);
        assertThat(result.metrics()).extracting(DashboardService.Metric::code).containsExactly("CATALOG_REVIEW");
        assertThat(result.metrics().getFirst().count()).isEqualTo(2);
        assertThat(result.degraded()).isFalse();
    }

    @Test
    void customerOrRevokedWorkPermissionCannotReadAnyCounts() {
        assertThatThrownBy(() -> service.read(new CurrentPrincipal(7, Set.of("CUSTOMER"), Set.of("catalog:manage"))))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.read(new CurrentPrincipal(7, Set.of("PRODUCT_OPERATOR"), Set.of())))
                .isInstanceOf(ApiException.class);
        verify(repository, never()).counts(any(), anyLong(), anyBoolean());
        verify(repository, never()).mayRead(anyLong(), anySet());
    }

    @Test
    void databaseFailureIsExplicitlyUnknownAndNeverZero() {
        when(principals.current()).thenReturn(Optional.of(support));
        when(repository.counts(Set.of(DashboardMetric.SUPPORT_ACTIVE), 7, false))
                .thenThrow(new DataAccessResourceFailureException("sensitive-internal-database-detail"));
        var result = service.read(support);
        assertThat(result.degraded()).isTrue();
        assertThat(result.metrics().getFirst().count()).isNull();
        assertThat(result.metrics().getFirst().status()).isEqualTo("UNAVAILABLE");
        assertThat(result.toString()).doesNotContain("sensitive-internal");
    }

    @Test
    void explicitCombinedAdminFulfillmentRoleGetsGlobalScopeAndMissingMetricDegradesOnlyItself() {
        when(principals.current()).thenReturn(Optional.of(combined));
        var metrics = Set.of(DashboardMetric.FULFILLMENT_WAITING, DashboardMetric.PLATFORM_ALERTS);
        when(repository.counts(metrics, 7, true)).thenReturn(Map.of(DashboardMetric.FULFILLMENT_WAITING, 3L));
        var result = service.read(combined);
        assertThat(result.metrics()).hasSize(2);
        assertThat(result.metrics().getFirst().count()).isEqualTo(3);
        assertThat(result.metrics().getLast().count()).isNull();
        assertThat(result.degraded()).isTrue();
    }

    @Test
    void currentDatabaseRevocationStopsCountsBeforeQuery() {
        when(repository.mayRead(eq(7L), anySet())).thenReturn(false);
        assertCode(() -> service.read(product), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).counts(any(), anyLong(), anyBoolean());
    }

    @Test
    void warmClaimedAdminMetricDroppedWhenCurrentDatabaseNoLongerGrantsIt() {
        when(principals.current()).thenReturn(Optional.of(combined));
        when(repository.mayRead(eq(7L), anySet())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            Set<DashboardMetric> metrics = invocation.getArgument(1);
            return metrics.equals(Set.of(DashboardMetric.FULFILLMENT_WAITING));
        });
        when(repository.counts(Set.of(DashboardMetric.FULFILLMENT_WAITING), 7, true))
                .thenReturn(Map.of(DashboardMetric.FULFILLMENT_WAITING, 2L));
        var result = service.read(combined);
        assertThat(result.metrics()).extracting(DashboardService.Metric::code).containsExactly("FULFILLMENT_WAITING");
        assertThat(result.metrics().getFirst().count()).isEqualTo(2);
        verify(repository, never()).counts(eq(Set.of(DashboardMetric.FULFILLMENT_WAITING, DashboardMetric.PLATFORM_ALERTS)), anyLong(), anyBoolean());
    }

    @Test
    void countsThenCurrentGrantRevocationWithholdsCounts() {
        var after = new AtomicBoolean();
        when(repository.mayRead(eq(7L), anySet())).thenAnswer(i -> !after.get());
        when(repository.counts(Set.of(DashboardMetric.CATALOG_REVIEW), 7, false)).thenAnswer(i -> {
            after.set(true);
            return Map.of(DashboardMetric.CATALOG_REVIEW, 2L);
        });
        assertCode(() -> service.read(product), ErrorCode.ACCESS_DENIED);
        verify(repository).counts(Set.of(DashboardMetric.CATALOG_REVIEW), 7, false);
    }

    @Test
    void countsThenIdentityChangeWithholdsCounts() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of("PRODUCT_OPERATOR"), Set.of("catalog:manage"))));
        when(repository.mayRead(anyLong(), anySet())).thenReturn(true);
        when(repository.counts(Set.of(DashboardMetric.CATALOG_REVIEW), 7, false)).thenAnswer(i -> {
            id.set(8);
            return Map.of(DashboardMetric.CATALOG_REVIEW, 2L);
        });
        assertCode(() -> service.read(product), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void currentAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayRead(eq(7L), anySet())).thenThrow(new DataAccessResourceFailureException("private pool details"));
        assertCode(() -> service.read(product), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).counts(any(), anyLong(), anyBoolean());
    }

    @Test
    void countsThenAuthorizationDependencyFailureIsUnavailable() {
        // currentlyGranted + authorize succeed; recheck then fails with a dependency outage
        when(repository.mayRead(eq(7L), anySet())).thenReturn(true, true)
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        when(repository.counts(Set.of(DashboardMetric.CATALOG_REVIEW), 7, false))
                .thenReturn(Map.of(DashboardMetric.CATALOG_REVIEW, 2L));
        assertCode(() -> service.read(product), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).counts(Set.of(DashboardMetric.CATALOG_REVIEW), 7, false);
    }

    @Test
    void absentAuthenticationDuringCurrentCheckStopsCountsBeforeQuery() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(() -> service.read(product), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).counts(any(), anyLong(), anyBoolean());
    }

    @Test
    void actorIdentityMismatchStopsCountsBeforeQuery() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(8, Set.of("PRODUCT_OPERATOR"), Set.of("catalog:manage"))));
        when(repository.mayRead(anyLong(), anySet())).thenReturn(true);
        assertCode(() -> service.read(product), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).counts(any(), anyLong(), anyBoolean());
    }

    private void assertCode(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }
}
