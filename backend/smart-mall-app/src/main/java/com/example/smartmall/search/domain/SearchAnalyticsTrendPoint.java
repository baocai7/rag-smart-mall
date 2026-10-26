package com.example.smartmall.search.domain;

import java.time.LocalDate;

public record SearchAnalyticsTrendPoint(
        LocalDate date, long searches, long noResults, long degraded, long unavailable, double averageLatencyMs) {
}
