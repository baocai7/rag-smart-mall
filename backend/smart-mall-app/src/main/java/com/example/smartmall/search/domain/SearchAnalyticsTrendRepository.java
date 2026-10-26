package com.example.smartmall.search.domain;

import java.time.LocalDate;
import java.util.List;

public interface SearchAnalyticsTrendRepository {
    List<SearchAnalyticsTrendPoint> findDailyTrends(LocalDate from, LocalDate to);
}
