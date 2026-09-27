package com.example.smartmall.catalog.domain;

public interface ProductAdministrationRepository {

    ManagedProductPage findPage(ManagedProductQuery query);
}
