package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.PublicProductRepository;
import java.util.List;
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
}
