package com.example.smartmall.catalog.domain;

public interface ProductSearchVersionRepository {
    /** Record a verified ES projection without decreasing the previously confirmed version. */
    boolean acknowledge(long productId, long appliedVersion);
}
