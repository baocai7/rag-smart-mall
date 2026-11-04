package com.example.smartmall.catalog.domain;

import java.util.Optional;

public interface ProductAdministrationRepository {

    boolean mayManage(long actor);

    ManagedProductPage findPage(ManagedProductQuery query);

    Optional<ManagedProductDetail> findDetail(long productId);
}
