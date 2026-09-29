package com.example.smartmall.catalog.domain;

import java.time.LocalDateTime;
import java.util.Optional;

public interface ProductStatusRepository {

    Optional<LockedProduct> findForUpdate(long productId);

    PublicationReadiness publicationReadiness(long productId, long categoryId);

    boolean updateStatus(
            long productId,
            String targetStatus,
            long expectedVersion,
            long actorUserId,
            LocalDateTime changedAt);

    void appendOutbox(ProductOutboxEvent event);

    void appendAudit(ProductStatusAudit audit);

    record LockedProduct(
            long id,
            long categoryId,
            String status,
            long version) {
    }

    record PublicationReadiness(
            boolean categoryEnabled,
            boolean mainImageActive,
            boolean sellableSkuPresent) {

        public boolean ready() {
            return categoryEnabled && mainImageActive && sellableSkuPresent;
        }
    }

    record ProductOutboxEvent(
            String eventId,
            long productId,
            long aggregateVersion,
            String eventType,
            String payloadJson,
            LocalDateTime createdAt) {
    }

    record ProductStatusAudit(
            String traceId,
            long actorUserId,
            String actorRoleCode,
            long productId,
            String beforeStatus,
            String afterStatus,
            long beforeVersion,
            long afterVersion,
            LocalDateTime createdAt) {
    }
}
