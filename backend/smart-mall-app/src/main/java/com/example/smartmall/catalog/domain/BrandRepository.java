package com.example.smartmall.catalog.domain;

import java.util.List;
import java.util.Optional;

public interface BrandRepository {

    List<String> findPublicNames();

    List<ManagedBrand> findAllManaged();

    Optional<BrandRecord> findForUpdate(long id);

    Optional<ManagedBrand> findManagedById(long id);

    boolean existsCode(String code, long excludedId);

    void insert(long id, String code, String name, String description, int sortOrder);

    boolean update(long id, String name, String description, int sortOrder, long expectedVersion);

    boolean updateStatus(long id, String status, long expectedVersion);

    boolean softDelete(long id, long expectedVersion);

    boolean hasOnSaleProduct(long brandId);

    boolean hasProductReference(long brandId);
}
