package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.search.application.SearchAnalyticsQueryService;
import com.example.smartmall.search.domain.SearchAnalyticsPage;
import com.example.smartmall.search.domain.SearchAnalyticsQuery;
import com.example.smartmall.search.domain.SearchAnalyticsRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SearchAnalyticsQueryServiceTests {
    private final SearchAnalyticsRepository repository = mock(SearchAnalyticsRepository.class);
    private final SearchAnalyticsQueryService service = new SearchAnalyticsQueryService(repository);

    @BeforeEach
    void setUp() {
        when(repository.findPage(any())).thenReturn(new SearchAnalyticsPage(List.of(), 0, 1, 20));
    }

    @Test
    void normalizesFiltersAndAppliesBoundedPaginationDefaults() {
        service.list("2026-10-20T00:00:00", "2026-10-20T23:59:59",
                " hmac:v1:" + "a".repeat(64) + " ", " no_results ", " bm25_fallback ", "2", "50");

        verify(repository).findPage(new SearchAnalyticsQuery(
                LocalDateTime.parse("2026-10-20T00:00:00"),
                LocalDateTime.parse("2026-10-20T23:59:59"), "hmac:v1:" + "a".repeat(64),
                "NO_RESULTS", "BM25_FALLBACK", 2, 50));
    }

    @Test
    void rejectsMalformedFiltersReversedRangeAndOutOfBoundsPaginationBeforeQuery() {
        assertValidation(() -> service.list("not-a-date", null, null, null, null, null, null));
        assertValidation(() -> service.list("2026-10-21T00:00:00", "2026-10-20T00:00:00",
                null, null, null, null, null));
        assertValidation(() -> service.list(null, null, "plain search text", null, null, null, null));
        assertValidation(() -> service.list(null, null, null, "UNKNOWN", null, null, null));
        assertValidation(() -> service.list(null, null, null, null, "VECTOR", null, null));
        assertValidation(() -> service.list(null, null, null, null, null, "10001", null));
        assertValidation(() -> service.list(null, null, null, null, null, null, "101"));
        verifyNoInteractions(repository);
    }

    private void assertValidation(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
