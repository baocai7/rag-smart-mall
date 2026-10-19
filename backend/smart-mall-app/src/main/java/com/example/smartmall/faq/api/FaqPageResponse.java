package com.example.smartmall.faq.api;

import com.example.smartmall.faq.domain.FaqPage;
import java.util.List;

public record FaqPageResponse(List<FaqResponse> items, long total, int page, int size) {
    static FaqPageResponse from(FaqPage value) {
        return new FaqPageResponse(value.items().stream().map(FaqResponse::from).toList(),
                value.total(), value.page(), value.size());
    }
}
