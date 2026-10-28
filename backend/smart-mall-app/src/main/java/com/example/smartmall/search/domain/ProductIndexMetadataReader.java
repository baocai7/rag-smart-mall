package com.example.smartmall.search.domain;

/** A bounded, realtime document GET; no product body, vector or mutation crosses this port. */
public interface ProductIndexMetadataReader {
    Observation read(ProductSearchIndexContract index, long productId);

    record Observation(boolean present, Long sourceVersion, Long externalVersion, String status,
            boolean validMetadata) { }
}
