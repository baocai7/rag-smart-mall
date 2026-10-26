package com.example.smartmall.search.domain;

public interface SearchAnalyticsRepository {
    SearchAnalyticsPage findPage(SearchAnalyticsQuery query);
}
