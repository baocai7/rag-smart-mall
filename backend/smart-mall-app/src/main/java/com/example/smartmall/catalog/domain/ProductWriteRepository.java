package com.example.smartmall.catalog.domain;

import java.util.Optional;

public interface ProductWriteRepository {

    Optional<ProductRecord> findForUpdate(long id);

    boolean existsProductNo(String productNo, long excludedId);

    boolean categoryExists(long categoryId);

    boolean brandExists(long brandId);

    void insert(
            long id,
            String productNo,
            long categoryId,
            Long brandId,
            String title,
            String subtitle,
            String sellingPoints,
            String detailHtml,
            String servicePolicy,
            long actorUserId);

    boolean update(
            long id,
            long categoryId,
            Long brandId,
            String title,
            String subtitle,
            String sellingPoints,
            String detailHtml,
            String servicePolicy,
            long expectedVersion,
            long actorUserId);

    boolean bumpVersion(long id, long expectedVersion, long actorUserId);

    record ProductRecord(
            long id,
            String productNo,
            long categoryId,
            Long brandId,
            String title,
            String subtitle,
            String sellingPoints,
            String detailHtml,
            String servicePolicy,
            String status,
            long version) {
    }
}
