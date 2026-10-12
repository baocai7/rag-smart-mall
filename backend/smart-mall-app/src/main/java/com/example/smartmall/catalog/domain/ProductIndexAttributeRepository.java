package com.example.smartmall.catalog.domain;

import java.util.List;

/** Catalog owns the query of product attributes exported to the search read model. */
public interface ProductIndexAttributeRepository {
    List<Attribute> findEnabled(long productId);

    record Attribute(String code, String name, String value) { }
}
