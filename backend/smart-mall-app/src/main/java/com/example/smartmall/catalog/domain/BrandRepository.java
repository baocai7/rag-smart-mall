package com.example.smartmall.catalog.domain;

import java.util.List;

public interface BrandRepository {

    List<ManagedBrand> findAllManaged();
}
