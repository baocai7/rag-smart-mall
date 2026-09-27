package com.example.smartmall.file.infrastructure;

import com.example.smartmall.file.domain.FileObjectRepository;
import com.example.smartmall.file.domain.PublicFileObject;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcFileObjectRepository implements FileObjectRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcFileObjectRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<PublicFileObject> findPublicProductMedia(long fileId) {
        List<PublicFileObject> rows = jdbcTemplate.query("""
                SELECT f.id, f.bucket, f.object_key
                FROM sys_file_object f
                WHERE f.id = ?
                  AND f.biz_type = 'PRODUCT_MEDIA'
                  AND f.status = 'ACTIVE'
                  AND f.deleted_at IS NULL
                  AND EXISTS (
                    SELECT 1
                    FROM mall_product_media pm
                    JOIN mall_product p ON p.id = pm.product_id
                    WHERE pm.file_id = f.id
                      AND p.status = 'ON_SALE'
                      AND p.deleted_at IS NULL
                  )
                """, (resultSet, rowNumber) -> new PublicFileObject(
                resultSet.getLong("id"),
                resultSet.getString("bucket"),
                resultSet.getString("object_key")), fileId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public Optional<PublicFileObject> findManagedProductMedia(long fileId) {
        List<PublicFileObject> rows = jdbcTemplate.query("""
                SELECT f.id, f.bucket, f.object_key
                FROM sys_file_object f
                WHERE f.id = ?
                  AND f.biz_type = 'PRODUCT_MEDIA'
                  AND f.status = 'ACTIVE'
                  AND f.deleted_at IS NULL
                  AND EXISTS (
                    SELECT 1
                    FROM mall_product_media pm
                    JOIN mall_product p ON p.id = pm.product_id
                    WHERE pm.file_id = f.id AND p.deleted_at IS NULL
                  )
                """, (resultSet, rowNumber) -> new PublicFileObject(
                resultSet.getLong("id"),
                resultSet.getString("bucket"),
                resultSet.getString("object_key")), fileId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }
}
