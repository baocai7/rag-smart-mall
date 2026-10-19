package com.example.smartmall.faq.api;

import com.example.smartmall.faq.domain.FaqDetail;
import java.util.List;

public record FaqDetailResponse(FaqResponse faq, List<FaqVersionResponse> versions) {
    static FaqDetailResponse from(FaqDetail value) {
        return new FaqDetailResponse(FaqResponse.from(value.faq()),
                value.versions().stream().map(FaqVersionResponse::from).toList());
    }
}
