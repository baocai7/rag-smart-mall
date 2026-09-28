package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.ProductMediaWriteRepository;
import com.example.smartmall.catalog.domain.ProductMediaWriteRepository.FileRecord;
import com.example.smartmall.catalog.domain.ProductMediaWriteRepository.MediaRecord;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcProductMediaWriteRepository implements ProductMediaWriteRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcProductMediaWriteRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<FileRecord> findActiveProductMediaFile(long fileId) {
        List<FileRecord> rows = jdbcTemplate.query("""
                SELECT id, content_type
                FROM sys_file_object
                WHERE id = ?
                  AND biz_type = 'PRODUCT_MEDIA'
                  AND status = 'ACTIVE'
                  AND deleted_at IS NULL
                """, (resultSet, rowNumber) -> new FileRecord(
                resultSet.getLong("id"), resultSet.getString("content_type")), fileId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public Optional<MediaRecord> findForUpdate(long productId, long fileId) {
        List<MediaRecord> rows = jdbcTemplate.query("""
                SELECT product_id, file_id, media_type, is_main
                FROM mall_product_media
                WHERE product_id = ? AND file_id = ?
                FOR UPDATE
                """, (resultSet, rowNumber) -> new MediaRecord(
                resultSet.getLong("product_id"),
                resultSet.getLong("file_id"),
                resultSet.getString("media_type"),
                resultSet.getBoolean("is_main")), productId, fileId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public boolean existsAssociation(long productId, long fileId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_product_media
                WHERE product_id = ? AND file_id = ?
                """, Integer.class, productId, fileId);
        return count != null && count > 0;
    }

    @Override
    public void clearMain(long productId) {
        jdbcTemplate.update("""
                UPDATE mall_product_media SET is_main = 0
                WHERE product_id = ? AND is_main = 1
                """, productId);
    }

    @Override
    public void insert(long id, long productId, long fileId, String mediaType,
            boolean main, int sortOrder, String altText) {
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order, alt_text)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, productId, fileId, mediaType, main, sortOrder, altText);
    }

    @Override
    public boolean update(long productId, long fileId, String mediaType,
            boolean main, int sortOrder, String altText) {
        return jdbcTemplate.update("""
                UPDATE mall_product_media
                SET media_type = ?, is_main = ?, sort_order = ?, alt_text = ?
                WHERE product_id = ? AND file_id = ?
                """, mediaType, main, sortOrder, altText, productId, fileId) == 1;
    }

    @Override
    public boolean delete(long productId, long fileId) {
        return jdbcTemplate.update("""
                DELETE FROM mall_product_media WHERE product_id = ? AND file_id = ?
                """, productId, fileId) == 1;
    }
}
