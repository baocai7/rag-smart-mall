package com.example.smartmall.catalog.domain;

import java.util.Optional;

public interface ProductAdministrationRepository {

    ManagedProductPage findPage(ManagedProductQuery query);

    Optional<ManagedProductDetail> findDetail(long productId);
}
