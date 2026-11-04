package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.search.application.SearchAnalyticsTrendService;
import com.example.smartmall.search.domain.SearchAnalyticsTrendPoint;
import com.example.smartmall.search.domain.SearchAnalyticsTrendRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SearchAnalyticsTrendServiceTests {
    private final SearchAnalyticsTrendRepository repository = mock(SearchAnalyticsTrendRepository.class);
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    private final SearchAnalyticsTrendService service = new SearchAnalyticsTrendService(repository, principals);

    @BeforeEach
    void setUp() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(repository.mayManage(7)).thenReturn(true);
        when(repository.findDailyTrends(any(), any())).thenReturn(List.of());
    }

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

    @Test
    void absentAuthenticationStopsBeforeQuery() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(() -> service.daily("2026-10-01", "2026-10-03"), ErrorCode.UNAUTHORIZED);
        verify(repository, org.mockito.Mockito.never()).findDailyTrends(any(), any());
    }

    @Test
    void currentDatabaseRevocationStopsBeforeQuery() {
        when(repository.mayManage(7)).thenReturn(false);
        assertCode(() -> service.daily("2026-10-01", "2026-10-03"), ErrorCode.ACCESS_DENIED);
        verify(repository, org.mockito.Mockito.never()).findDailyTrends(any(), any());
    }

    @Test
    void trendsReadThenCurrentGrantRevocationWithholdsPoints() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findDailyTrends(any(), any())).thenAnswer(i -> {
            after.set(true);
            return List.of(new SearchAnalyticsTrendPoint(LocalDate.parse("2026-10-01"), 4, 1, 0, 0, 12.5));
        });
        assertCode(() -> service.daily("2026-10-01", "2026-10-03"), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void trendsReadThenIdentityChangeWithholdsPoints() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        when(repository.mayManage(anyLong())).thenReturn(true);
        when(repository.findDailyTrends(any(), any())).thenAnswer(i -> {
            id.set(8);
            return List.of();
        });
        assertCode(() -> service.daily("2026-10-01", "2026-10-03"), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void trendsReadThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayManage(7)).thenReturn(true)
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private pool details"));
        assertCode(() -> service.daily("2026-10-01", "2026-10-03"), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).findDailyTrends(any(), any());
    }

    private void assertCode(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }

    private void assertValidation(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
