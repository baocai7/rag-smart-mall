package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.application.ProductStatusChangeResult;

public record ProductStatusChangeResponse(
        AdminProductDetailResponse product,
        String outboxEventId) {

    public static ProductStatusChangeResponse from(ProductStatusChangeResult result) {
        return new ProductStatusChangeResponse(
                AdminProductDetailResponse.from(result.product()),
                result.outboxEventId());
    }
}
