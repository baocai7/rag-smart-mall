package com.example.smartmall.search.domain;

import java.time.LocalDateTime;
import java.util.Optional;

/** SQL facts only. A confirmed projection version is not a live Elasticsearch observation. */
public interface ProductIndexDiagnosticRepository {
    boolean mayRead(long actor);
    Optional<ProductState> product(long productId);
    LocalDateTime lastIncrementalSuccessAt(long productId);

    record ProductState(long id, long businessVersion, long confirmedVersion, String status, boolean deleted) { }
}
