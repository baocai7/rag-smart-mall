package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.search.domain.SearchAnalyticsQuery;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class JdbcSearchAnalyticsRepositoryTests {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);

    @Test
    void bindsAllOptionalFiltersAndKeepsResponseProjectionRedacted() {
        LocalDateTime from = LocalDateTime.parse("2026-10-20T00:00:00");
        LocalDateTime to = LocalDateTime.parse("2026-10-20T23:59:59");
        String fingerprint = "hmac:v1:" + "b".repeat(64);
        SearchAnalyticsQuery query = new SearchAnalyticsQuery(
                from, to, fingerprint, "NO_RESULTS", "BM25", 2, 10);
        when(jdbc.queryForObject(contains("SELECT COUNT(*)"), org.mockito.ArgumentMatchers.<Object[]>any(),
                eq(Long.class))).thenReturn(11L);
        when(jdbc.query(contains("SELECT id, normalized_query"),
                org.mockito.ArgumentMatchers.<Object[]>any(),
                org.mockito.ArgumentMatchers.<RowMapper<com.example.smartmall.search.domain.SearchAnalyticsEntry>>any()))
                .thenReturn(List.of());

        var page = new com.example.smartmall.search.infrastructure.JdbcSearchAnalyticsRepository(jdbc)
                .findPage(query);

        assertThat(page.total()).isEqualTo(11);
        assertThat(page.page()).isEqualTo(2);
        verify(jdbc).queryForObject(contains("normalized_query = ?"),
                eq(new Object[] { Timestamp.valueOf(from), Timestamp.valueOf(to), fingerprint,
                        "NO_RESULTS", "BM25" }), eq(Long.class));
        verify(jdbc).query(contains("JSON_EXTRACT(filters_json, '$.mode')"),
                eq(new Object[] { Timestamp.valueOf(from), Timestamp.valueOf(to), fingerprint,
                        "NO_RESULTS", "BM25", 10, 10L }),
                org.mockito.ArgumentMatchers.<RowMapper<com.example.smartmall.search.domain.SearchAnalyticsEntry>>any());
        assertThat("SELECT id, normalized_query").doesNotContain("user_id", "session_hash", "result_snapshot_json");
    }
}
