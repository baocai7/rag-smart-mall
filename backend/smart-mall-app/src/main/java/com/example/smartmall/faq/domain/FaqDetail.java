package com.example.smartmall.faq.domain;

import java.util.List;

public record FaqDetail(FaqSummary faq, List<FaqVersionSummary> versions) {
    public FaqDetail {
        versions = List.copyOf(versions);
    }
}
