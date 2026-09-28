package com.example.smartmall.catalog.domain;

import java.util.Optional;

public interface ProductMediaWriteRepository {

    Optional<FileRecord> findActiveProductMediaFile(long fileId);

    Optional<MediaRecord> findForUpdate(long productId, long fileId);

    boolean existsAssociation(long productId, long fileId);

    void clearMain(long productId);

    void insert(
            long id,
            long productId,
            long fileId,
            String mediaType,
            boolean main,
            int sortOrder,
            String altText);

    boolean update(
            long productId,
            long fileId,
            String mediaType,
            boolean main,
            int sortOrder,
            String altText);

    boolean delete(long productId, long fileId);

    record FileRecord(long id, String contentType) {
    }

    record MediaRecord(long productId, long fileId, String mediaType, boolean main) {
    }
}
