package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.PublicProductRepository;
import java.util.List;
import java.util.Map;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Hydrates at most 100 ES-selected IDs; never a keyword lookup or search fallback. */
@Service
public class PublicProductCardQueryService {
    private final PublicProductRepository repository;

    public PublicProductCardQueryService(PublicProductRepository repository) { this.repository = repository; }

    @Transactional(readOnly = true)
    public List<PublicProductCard> findByIds(List<Long> productIds) {
        if (productIds == null || productIds.size() > 100
                || productIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new IllegalArgumentException("Card enrichment requires at most 100 positive IDs.");
        }
        if (productIds.isEmpty()) { return List.of(); }
        return repository.findSummariesByIds(productIds.stream().distinct().toList()).stream()
                .map(item -> new PublicProductCard(Long.toString(item.id()), item.title(), item.brand(),
                        item.coverFileId() == null ? "" : "/api/v1/files/" + item.coverFileId() + "/content",
                        Long.toString(item.categoryId()), item.categoryName(), item.subtitle(),
                        item.defaultSkuId() == null ? null : Long.toString(item.defaultSkuId()))).toList();
    }

    @Transactional(readOnly = true)
    public List<GuideProductCard> findGuideEligible(List<Long> productIds, String categoryId,
            BigDecimal budgetMin, BigDecimal budgetMax, Map<String, String> specs,
            List<String> excludeBrands, boolean onlyInStock) {
        if (productIds == null || productIds.size() > 100
                || productIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new IllegalArgumentException("Guide enrichment requires at most 100 positive IDs.");
        }
        if (categoryId != null && !categoryId.matches("[1-9][0-9]{0,18}")
                || !validBudget(budgetMin) || !validBudget(budgetMax)
                || budgetMin != null && budgetMax != null && budgetMin.compareTo(budgetMax) > 0
                || specs == null || specs.size() > 10 || specs.entrySet().stream().anyMatch(e ->
                        e.getKey() == null || !e.getKey().matches("[A-Za-z0-9_-]{1,64}")
                                || e.getValue() == null || e.getValue().isBlank() || e.getValue().length() > 128)
                || excludeBrands == null || excludeBrands.size() > 10 || excludeBrands.stream()
                        .anyMatch(b -> b == null || b.isBlank() || b.length() > 128)) {
            throw new IllegalArgumentException("Invalid guide eligibility constraints.");
        }
        if (productIds.isEmpty()) return List.of();
        return repository.findGuideEligibleByIds(productIds.stream().distinct().toList(), categoryId,
                budgetMin, budgetMax, specs, excludeBrands, onlyInStock).stream().map(item -> new GuideProductCard(
                        new PublicProductCard(Long.toString(item.id()), item.title(), item.brand(),
                                item.coverFileId() == null ? "" : "/api/v1/files/" + item.coverFileId() + "/content",
                                Long.toString(item.categoryId()), item.categoryName(), item.subtitle(),
                                Long.toString(item.defaultSkuId())), item.price())).toList();
    }

    private boolean validBudget(BigDecimal value) {
        return value == null || value.signum() >= 0 && value.stripTrailingZeros().scale() <= 2
                && value.compareTo(new BigDecimal("9999999999.99")) <= 0;
    }
}
