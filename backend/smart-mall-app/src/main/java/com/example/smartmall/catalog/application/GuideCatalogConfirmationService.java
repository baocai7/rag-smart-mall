package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.GuideCatalogRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Current semantic catalog proof for a short-lived confirmation; not a catalog lock across HTTP requests. */
@Service
public class GuideCatalogConfirmationService {
    private final GuideCatalogRepository repository;
    private final GuideCatalogMappingService mapping;
    private final ObjectMapper json;
    public GuideCatalogConfirmationService(GuideCatalogRepository repository, GuideCatalogMappingService mapping, ObjectMapper json) {
        this.repository = repository; this.mapping = mapping; this.json = json;
    }

    @Transactional(readOnly = true)
    public Optional<String> fingerprint(String categoryId, Map<String, String> specs, List<String> brands) {
        String label = null;
        if (categoryId != null) {
            if (!categoryId.matches("[1-9][0-9]{0,18}")) throw new IllegalArgumentException("Invalid categoryId.");
            var labels = repository.findCategoryNames(Long.parseLong(categoryId));
            if (labels.size() != 1) return Optional.empty();
            label = labels.getFirst();
        }
        var resolved = mapping.resolve(label, specs.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(e -> new GuideCatalogMappingService.Spec(e.getKey(), e.getValue())).toList(), brands);
        if (!"MAPPED".equals(resolved.outcome()) || !Objects.equals(categoryId, resolved.categoryId())
                || !specs.equals(resolved.specs()) || !brands.equals(resolved.excludeBrands())) return Optional.empty();
        List<Object> proof = new ArrayList<>();
        proof.add(categoryId); proof.add(label);
        for (var entry : new TreeMap<>(specs).entrySet()) {
            var attributes = repository.findSkuAttributes(Long.parseLong(categoryId), entry.getKey());
            if (attributes.size() != 1) return Optional.empty();
            var attribute = attributes.getFirst();
            proof.add(List.of(attribute.code(), attribute.valueType(), attribute.optionJson(), entry.getValue()));
        }
        for (var brand : brands) {
            var ids = repository.findBrandIds(brand);
            if (ids.size() != 1) return Optional.empty();
            proof.add(List.of(brand, ids.getFirst()));
        }
        try {
            return Optional.of(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(json.writeValueAsString(proof).getBytes(StandardCharsets.UTF_8))));
        } catch (Exception ex) { throw new IllegalStateException("Catalog confirmation proof is unavailable."); }
    }
}
