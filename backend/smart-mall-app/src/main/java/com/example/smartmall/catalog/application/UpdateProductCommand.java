package com.example.smartmall.catalog.application;

import java.util.List;

public record UpdateProductCommand(
        Long categoryId,
        boolean brandIdSpecified,
        Long brandId,
        String title,
        boolean subtitleSpecified,
        String subtitle,
        boolean sellingPointsSpecified,
        List<String> sellingPoints,
        boolean descriptionSpecified,
        String description,
        boolean servicePolicySpecified,
        String servicePolicy,
        long expectedVersion,
        long actorUserId) {
}
