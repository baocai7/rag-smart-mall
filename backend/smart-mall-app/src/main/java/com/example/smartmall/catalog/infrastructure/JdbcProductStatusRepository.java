package com.example.smartmall.catalog.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.catalog.domain.ProductStatusRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcProductStatusRepository implements ProductStatusRepository {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public JdbcProductStatusRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public Optional<LockedProduct> findForUpdate(long productId) {
        List<LockedProduct> rows = jdbcTemplate.query("""
                SELECT id, category_id, status, version
                FROM mall_product
                WHERE id = ? AND deleted_at IS NULL
                FOR UPDATE
                """, (resultSet, rowNumber) -> new LockedProduct(
                resultSet.getLong("id"),
                resultSet.getLong("category_id"),
                resultSet.getString("status"),
                resultSet.getLong("version")), productId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public PublicationReadiness publicationReadiness(long productId, long categoryId) {
        return jdbcTemplate.queryForObject("""
                SELECT
                  EXISTS(
                    SELECT 1 FROM mall_category c
                    WHERE c.id = ? AND c.status = 'ENABLED' AND c.deleted_at IS NULL
                  ) AS category_enabled,
                  EXISTS(
                    SELECT 1
                    FROM mall_product_media pm
                    JOIN sys_file_object f ON f.id = pm.file_id
                    WHERE pm.product_id = ? AND pm.is_main = 1 AND pm.media_type = 'IMAGE'
                      AND f.status = 'ACTIVE' AND f.biz_type = 'PRODUCT_MEDIA'
                      AND f.content_type LIKE 'image/%' AND f.deleted_at IS NULL
                  ) AS main_image_active,
                  EXISTS(
                    SELECT 1 FROM mall_sku s
                    WHERE s.product_id = ? AND s.status = 'ENABLED' AND s.deleted_at IS NULL
                  ) AS sellable_sku_present
                """, (resultSet, rowNumber) -> new PublicationReadiness(
                resultSet.getBoolean("category_enabled"),
                resultSet.getBoolean("main_image_active"),
                resultSet.getBoolean("sellable_sku_present")),
                categoryId, productId, productId);
    }

    @Override
    public boolean updateStatus(long productId, String targetStatus, long expectedVersion,
            long actorUserId, LocalDateTime changedAt) {
        return jdbcTemplate.update("""
                UPDATE mall_product
                SET status = ?, version = version + 1, updated_by = ?,
                    published_at = CASE
                      WHEN ? = 'ON_SALE' THEN COALESCE(published_at, ?)
                      ELSE published_at
                    END
                WHERE id = ? AND version = ? AND deleted_at IS NULL
                """, targetStatus, actorUserId, targetStatus, changedAt,
                productId, expectedVersion) == 1;
    }

    @Override
    public void appendOutbox(ProductOutboxEvent event) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO ops_outbox_event
                  (id, event_id, aggregate_type, aggregate_id, aggregate_version,
                   event_type, payload_json, status, next_attempt_at, created_at, updated_at)
                VALUES (?, ?, 'PRODUCT', ?, ?, ?, CAST(? AS JSON), 'NEW', ?, ?, ?)
                """, IdWorker.getId(), event.eventId(), event.productId(),
                event.aggregateVersion(), event.eventType(), event.payloadJson(),
                event.createdAt(), event.createdAt(), event.createdAt()), "product outbox event");
    }

    @Override
    public void appendAudit(ProductStatusAudit audit) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO sys_audit_log
                  (id, trace_id, actor_user_id, actor_role_code, action_code,
                   target_type, target_id, result_code, before_json, after_json, created_at)
                VALUES (?, ?, ?, ?, 'PRODUCT_STATUS_CHANGED', 'MALL_PRODUCT', ?,
                        'SUCCESS', CAST(? AS JSON), CAST(? AS JSON), ?)
                """, IdWorker.getId(), audit.traceId(), audit.actorUserId(),
                audit.actorRoleCode(), Long.toUnsignedString(audit.productId()),
                auditJson(audit.beforeStatus(), audit.beforeVersion()),
                auditJson(audit.afterStatus(), audit.afterVersion()), audit.createdAt()),
                "product status audit");
    }

    private String auditJson(String status, long version) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "status", status,
                    "version", version));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Product status audit JSON could not be serialized", exception);
        }
    }

    private void requireSingleRow(int affectedRows, String operation) {
        if (affectedRows != 1) {
            throw new IllegalStateException("Expected one row while writing " + operation);
        }
    }
}
