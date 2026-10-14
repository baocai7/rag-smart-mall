package com.example.smartmall.search.domain;

import java.util.List;

public record ProductIndexJobPage(
        List<ProductIndexJobSummary> items,
        long total,
        int page,
        int size) {
}
