package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.admin.application.DashboardService;
import com.example.smartmall.admin.domain.DashboardMetric;
import com.example.smartmall.admin.domain.DashboardRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.security.CurrentPrincipal;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

class DashboardServiceTests {
    final DashboardRepository repository = mock(DashboardRepository.class);
    final DashboardService service = new DashboardService(repository);

    @Test
    void requiresBothWorkRoleAndPermissionAndOmitsForeignRepositoryResults() {
        var allowed = Set.of(DashboardMetric.CATALOG_REVIEW);
        when(repository.counts(allowed, 7, false)).thenReturn(Map.of(DashboardMetric.CATALOG_REVIEW, 2L,
                DashboardMetric.PLATFORM_ALERTS, 99L));
        var result = service.read(new CurrentPrincipal(7, Set.of("PRODUCT_OPERATOR"), Set.of("catalog:manage")));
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
        verifyNoInteractions(repository);
    }

    @Test
    void databaseFailureIsExplicitlyUnknownAndNeverZero() {
        when(repository.counts(Set.of(DashboardMetric.SUPPORT_ACTIVE), 7, false))
                .thenThrow(new DataAccessResourceFailureException("sensitive-internal-database-detail"));
        var result = service.read(new CurrentPrincipal(7, Set.of("CUSTOMER_SERVICE"), Set.of("cs-conversation:read")));
        assertThat(result.degraded()).isTrue();
        assertThat(result.metrics().getFirst().count()).isNull();
        assertThat(result.metrics().getFirst().status()).isEqualTo("UNAVAILABLE");
        assertThat(result.toString()).doesNotContain("sensitive-internal");
    }

    @Test
    void explicitCombinedAdminFulfillmentRoleGetsGlobalScopeAndMissingMetricDegradesOnlyItself() {
        var metrics = Set.of(DashboardMetric.FULFILLMENT_WAITING, DashboardMetric.PLATFORM_ALERTS);
        when(repository.counts(metrics, 7, true)).thenReturn(Map.of(DashboardMetric.FULFILLMENT_WAITING, 3L));
        var result = service.read(new CurrentPrincipal(7, Set.of("PLATFORM_ADMIN", "FULFILLMENT_OPERATOR"),
                Set.of("fulfillment:manage", "health:read")));
        assertThat(result.metrics()).hasSize(2);
        assertThat(result.metrics().getFirst().count()).isEqualTo(3);
        assertThat(result.metrics().getLast().count()).isNull();
        assertThat(result.degraded()).isTrue();
    }
}
