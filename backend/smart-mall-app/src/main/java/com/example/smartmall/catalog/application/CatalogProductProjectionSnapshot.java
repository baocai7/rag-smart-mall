package com.example.smartmall.catalog.application;

import java.util.Optional;

/** The latest catalog version and its searchable view are read in one consistent transaction. */
public record CatalogProductProjectionSnapshot(long productId, long version,
        Optional<CatalogProductIndexView> product) {
    public CatalogProductProjectionSnapshot {
        if (productId <= 0 || version < 0 || version == Long.MAX_VALUE || product == null
                || (product.isPresent() && (product.get().id() != productId || product.get().version() != version))) {
            throw new IllegalArgumentException("Catalog projection identity or version is inconsistent.");
        }
    }
}
