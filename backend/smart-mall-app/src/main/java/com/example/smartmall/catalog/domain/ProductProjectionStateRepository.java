package com.example.smartmall.catalog.domain;

import java.util.Optional;

public interface ProductProjectionStateRepository {
    Optional<State> find(long productId);

    record State(long id, long version, String status, boolean deleted) { }
}
