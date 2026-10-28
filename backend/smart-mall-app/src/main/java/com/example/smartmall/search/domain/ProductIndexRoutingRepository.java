package com.example.smartmall.search.domain;

import java.time.LocalDateTime;
import java.util.Optional;

public interface ProductIndexRoutingRepository {
    Optional<ProductIndexRoute> find(String namespace);
    boolean abandonUnpublishedBuilding(String namespace,long jobId,LocalDateTime now);
}
