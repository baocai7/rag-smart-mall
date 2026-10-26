package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.search.api.AdminSearchAnalyticsController;
import com.example.smartmall.search.application.SearchAnalyticsQueryService;
import com.example.smartmall.search.application.SearchAnalyticsTrendService;
import com.example.smartmall.search.domain.SearchAnalyticsEntry;
import com.example.smartmall.search.domain.SearchAnalyticsPage;
import com.example.smartmall.search.domain.SearchAnalyticsTrendPoint;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

class AdminSearchAnalyticsControllerTests {
    private final SearchAnalyticsQueryService queryService = mock(SearchAnalyticsQueryService.class);
    private final SearchAnalyticsTrendService trendService = mock(SearchAnalyticsTrendService.class);
    private final AdminSearchAnalyticsController controller =
            new AdminSearchAnalyticsController(queryService, trendService);

    @Test
    void mapsAnalyticsQueryParametersAndResponseEntries() {
        var entry = new SearchAnalyticsEntry(Long.MIN_VALUE, "hmac:v1:" + "a".repeat(64),
                "NO_RESULTS", "BM25", 0, 0, 37, "trace-1",
                LocalDateTime.parse("2026-10-20T12:34:56"));
        when(queryService.list("from", "to", "fingerprint", "outcome", "mode", "2", "50"))
                .thenReturn(new SearchAnalyticsPage(List.of(entry), 1, 2, 50));

        var response = controller.list("from", "to", "fingerprint", "outcome", "mode", "2", "50");

        assertThat(response.getBody()).isNotNull();
        var page = response.getBody().data();
        assertThat(page.total()).isEqualTo(1);
        assertThat(page.page()).isEqualTo(2);
        assertThat(page.size()).isEqualTo(50);
        assertThat(page.items()).containsExactly(new AdminSearchAnalyticsController.SearchAnalyticsEntryResponse(
                Long.toUnsignedString(Long.MIN_VALUE), "hmac:v1:" + "a".repeat(64),
                "NO_RESULTS", "BM25", 0, 0, 37, "trace-1",
                LocalDateTime.parse("2026-10-20T12:34:56")));
        verify(queryService).list("from", "to", "fingerprint", "outcome", "mode", "2", "50");
    }

    @Test
    void mapsDailyTrendParametersAndResponse() {
        var points = List.of(new SearchAnalyticsTrendPoint(LocalDate.parse("2026-10-20"),
                12, 2, 1, 0, 18.5));
        when(trendService.daily("2026-10-20", "2026-10-20")).thenReturn(points);

        var response = controller.dailyTrends("2026-10-20", "2026-10-20");

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().data()).containsExactlyElementsOf(points);
        verify(trendService).daily("2026-10-20", "2026-10-20");
    }

    @Test
    void protectsBothEndpointsWithCatalogManageAuthority() throws NoSuchMethodException {
        assertThat(preAuthorize("dailyTrends", String.class, String.class).value())
                .isEqualTo("hasAuthority('catalog:manage')");
        assertThat(preAuthorize("list", String.class, String.class, String.class, String.class,
                String.class, String.class, String.class).value())
                .isEqualTo("hasAuthority('catalog:manage')");
    }

    private PreAuthorize preAuthorize(String methodName, Class<?>... parameterTypes)
            throws NoSuchMethodException {
        Method method = AdminSearchAnalyticsController.class.getDeclaredMethod(methodName, parameterTypes);
        return method.getAnnotation(PreAuthorize.class);
    }
}
