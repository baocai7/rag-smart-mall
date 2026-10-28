package com.example.smartmall.catalog.domain;

import java.util.Optional;

public interface ProductProjectionStateRepository {
    Optional<State> find(long productId);

    java.util.List<Long> scanAfter(long afterId,int limit);
    Counts counts();
    record Counts(long products,long onSaleProducts) { }

    record State(long id, long version, String status, boolean deleted) { }
}
