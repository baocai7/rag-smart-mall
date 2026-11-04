package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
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
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SearchAnalyticsQueryServiceTests {
    private final SearchAnalyticsRepository repository = mock(SearchAnalyticsRepository.class);
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    private final SearchAnalyticsQueryService service = new SearchAnalyticsQueryService(repository, principals);

    @BeforeEach
    void setUp() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(repository.mayManage(7)).thenReturn(true);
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

    @Test
    void absentAuthenticationStopsBeforeQuery() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(() -> service.list(null, null, null, null, null, null, null), ErrorCode.UNAUTHORIZED);
        verify(repository, org.mockito.Mockito.never()).findPage(any());
    }

    @Test
    void currentDatabaseRevocationStopsBeforeQuery() {
        when(repository.mayManage(7)).thenReturn(false);
        assertCode(() -> service.list(null, null, null, null, null, null, null), ErrorCode.ACCESS_DENIED);
        verify(repository, org.mockito.Mockito.never()).findPage(any());
    }

    @Test
    void listReadThenCurrentGrantRevocationWithholdsPage() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findPage(any())).thenAnswer(i -> {
            after.set(true);
            return new SearchAnalyticsPage(List.of(), 1, 1, 20);
        });
        assertCode(() -> service.list(null, null, null, null, null, null, null), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void listReadThenIdentityChangeWithholdsPage() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        when(repository.mayManage(anyLong())).thenReturn(true);
        when(repository.findPage(any())).thenAnswer(i -> {
            id.set(8);
            return new SearchAnalyticsPage(List.of(), 0, 1, 20);
        });
        assertCode(() -> service.list(null, null, null, null, null, null, null), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void listReadThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayManage(7)).thenReturn(true)
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private pool details"));
        assertCode(() -> service.list(null, null, null, null, null, null, null), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).findPage(any());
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
