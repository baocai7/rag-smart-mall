package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.ManagedProductDetail;

public record ProductStatusChangeResult(
        ManagedProductDetail product,
        String outboxEventId) {
}
