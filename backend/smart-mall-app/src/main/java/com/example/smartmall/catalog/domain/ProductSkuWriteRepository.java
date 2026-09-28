package com.example.smartmall.catalog.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface ProductSkuWriteRepository {

    Optional<SkuRecord> findForUpdate(long productId, long skuId);

    List<SkuAttributeDefinition> findSkuAttributeDefinitions(long categoryId);

    boolean existsSkuCode(String skuCode, long excludedId);

    boolean existsBarcode(String barcode, long excludedId);

    boolean existsSpecHash(long productId, byte[] specHash, long excludedId);

    boolean hasOrderReference(long skuId);

    void insert(
            long id,
            long productId,
            String skuCode,
            String barcode,
            String specJson,
            byte[] specHash,
            BigDecimal salePrice,
            BigDecimal marketPrice,
            int weightGrams,
            String status,
            int sortOrder);

    void insertSpecs(long skuId, List<SkuSpecValue> specs);

    boolean update(
            long id,
            long productId,
            String skuCode,
            String barcode,
            String specJson,
            byte[] specHash,
            BigDecimal salePrice,
            BigDecimal marketPrice,
            int weightGrams,
            String status,
            int sortOrder,
            long expectedVersion);

    void deleteSpecs(long skuId);

    boolean softDelete(long id, long productId, long expectedVersion);

    record SkuRecord(
            long id,
            long productId,
            String skuCode,
            String barcode,
            String status,
            long version) {
    }

    record SkuAttributeDefinition(
            long attributeId,
            String valueType,
            String optionJson,
            boolean required,
            int sortOrder) {
    }

    record SkuSpecValue(
            long attributeId,
            String optionCode,
            String valueText,
            int sortOrder) {
    }
}
