package com.example.smartmall.search.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Explicit input only. Category is a leaf ID; specs are exact SKU spec codes/values, not inferred prose. */
public record GuideCandidateCriteria(String text, String categoryId, BigDecimal budgetMin,
        BigDecimal budgetMax, String scenario, Map<String, String> specs, List<String> excludeBrands,
        boolean onlyInStock) {
    public GuideCandidateCriteria {
        var validated = new ProductSearchQuery(text, categoryId, null, budgetMin, budgetMax,
                onlyInStock, 1, 100, List.of());
        text = validated.text();
        categoryId = validated.categoryId();
        scenario = scenario == null || scenario.isBlank() ? null : scenario.trim();
        if (scenario != null && scenario.length() > 200) {
            throw new IllegalArgumentException("scenario must be at most 200 characters.");
        }
        specs = specs == null ? Map.of() : Map.copyOf(specs);
        excludeBrands = excludeBrands == null ? List.of() : List.copyOf(excludeBrands);
        if (specs.size() > 10 || specs.entrySet().stream().anyMatch(e ->
                !e.getKey().matches("[A-Za-z0-9_-]{1,64}") || e.getValue().isBlank()
                        || e.getValue().length() > 128 || !e.getValue().equals(e.getValue().trim()))
                || excludeBrands.size() > 10 || excludeBrands.stream().anyMatch(b -> b.isBlank()
                        || b.length() > 128 || !b.equals(b.trim()))) {
            throw new IllegalArgumentException("Guide hard constraints exceed their bounded schema.");
        }
        excludeBrands = excludeBrands.stream().distinct().toList();
    }

    public String embeddingText() {
        return scenario == null ? text : text + "\n" + scenario;
    }
}
