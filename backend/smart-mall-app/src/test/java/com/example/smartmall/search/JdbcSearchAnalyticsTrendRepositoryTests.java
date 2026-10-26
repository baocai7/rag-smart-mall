package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.search.domain.SearchAnalyticsTrendPoint;
import com.example.smartmall.search.infrastructure.JdbcSearchAnalyticsTrendRepository;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class JdbcSearchAnalyticsTrendRepositoryTests {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);

    @Test
    void aggregatesOnlyRedactedOutcomeAndLatencyFieldsWithinHalfOpenRange() {
        LocalDate from = LocalDate.parse("2026-10-01");
        LocalDate to = LocalDate.parse("2026-10-03");
        when(jdbc.query(contains("GROUP BY DATE(created_at)"),
                org.mockito.ArgumentMatchers.<RowMapper<SearchAnalyticsTrendPoint>>any(),
                eq(Timestamp.valueOf(from.atStartOfDay())),
                eq(Timestamp.valueOf(to.plusDays(1).atStartOfDay()))))
                .thenReturn(List.of());

        var points = new JdbcSearchAnalyticsTrendRepository(jdbc).findDailyTrends(from, to);

        assertThat(points).isEmpty();
        verify(jdbc).query(contains("JSON_EXTRACT(filters_json, '$.outcome')"),
                org.mockito.ArgumentMatchers.<RowMapper<SearchAnalyticsTrendPoint>>any(),
                eq(Timestamp.valueOf(from.atStartOfDay())),
                eq(Timestamp.valueOf(to.plusDays(1).atStartOfDay())));
    }
}
