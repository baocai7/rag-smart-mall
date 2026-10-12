package com.example.smartmall.search.domain;

/** Version-aware write boundary for the rebuildable product search index. */
public interface ProductIndexStore {

    WriteOutcome upsert(ProductSearchIndexContract contract, ProductIndexDocument document);

    WriteOutcome delete(ProductSearchIndexContract contract, String productId, long targetVersion);

    enum WriteOutcome { APPLIED, REPLAYED, STALE }
}
