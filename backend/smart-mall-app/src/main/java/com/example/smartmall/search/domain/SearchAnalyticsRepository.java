package com.example.smartmall.search.domain;

public interface SearchAnalyticsRepository {
    boolean mayManage(long actor);
    SearchAnalyticsPage findPage(SearchAnalyticsQuery query);
}
