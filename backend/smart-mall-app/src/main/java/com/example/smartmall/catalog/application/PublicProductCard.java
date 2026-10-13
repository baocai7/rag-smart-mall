package com.example.smartmall.catalog.application;

/** Catalog application DTO for bounded search enrichment; no cross-module repository access. */
public record PublicProductCard(String id, String title, String brand, String cover,
        String categoryId, String categoryName, String subtitle, String defaultSkuId) { }
