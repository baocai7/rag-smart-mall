package com.example.smartmall.catalog.domain;

import java.util.List;

/** Exact, bounded lookup of current catalog definitions, never product search. */
public interface GuideCatalogRepository {
    List<Long> findLeafCategoryIds(String label);
    List<Attribute> findSkuAttributes(long categoryId, String label);
    List<String> findBrandNames(String label);
    List<String> findCategoryNames(long id);
    List<Long> findBrandIds(String label);
    record Attribute(String code, String valueType, String optionJson) { }
}
