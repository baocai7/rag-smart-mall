package com.example.smartmall.catalog.application;

import java.util.List;

public record CreateProductCommand(
        String productNo,
        Long categoryId,
        Long brandId,
        String title,
        String subtitle,
        List<String> sellingPoints,
        String description,
        String servicePolicy,
        long actorUserId) {
}
