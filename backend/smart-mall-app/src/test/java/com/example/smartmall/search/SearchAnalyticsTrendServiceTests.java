package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.search.application.SearchAnalyticsTrendService;
import com.example.smartmall.search.domain.SearchAnalyticsTrendPoint;
import com.example.smartmall.search.domain.SearchAnalyticsTrendRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class SearchAnalyticsTrendServiceTests {
    private final SearchAnalyticsTrendRepository repository = mock(SearchAnalyticsTrendRepository.class);
    private final SearchAnalyticsTrendService service = new SearchAnalyticsTrendService(repository);

    @Test
    void fillsMissingDaysAndPreservesRepositoryAggregates() {
        LocalDate from = LocalDate.parse("2026-10-01");
        LocalDate to = LocalDate.parse("2026-10-03");
        when(repository.findDailyTrends(from, to)).thenReturn(List.of(
                new SearchAnalyticsTrendPoint(from, 4, 1, 0, 0, 12.5)));

        var points = service.daily(" 2026-10-01 ", "2026-10-03");

        assertThat(points).containsExactly(
                new SearchAnalyticsTrendPoint(from, 4, 1, 0, 0, 12.5),
                new SearchAnalyticsTrendPoint(LocalDate.parse("2026-10-02"), 0, 0, 0, 0, 0),
                new SearchAnalyticsTrendPoint(to, 0, 0, 0, 0, 0));
        verify(repository).findDailyTrends(from, to);
    }

    @Test
    void rejectsMissingMalformedReversedAndOverlongRangesBeforeQuery() {
        assertValidation(() -> service.daily(null, "2026-10-03"));
        assertValidation(() -> service.daily("2026/10/01", "2026-10-03"));
        assertValidation(() -> service.daily("2026-10-04", "2026-10-03"));
        assertValidation(() -> service.daily("2026-01-01", "2026-04-01"));
        verifyNoInteractions(repository);
    }

    private void assertValidation(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
