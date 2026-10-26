package com.example.smartmall.file.infrastructure;

import com.example.smartmall.file.domain.FileObjectWriteRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcFileObjectWriteRepository implements FileObjectWriteRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcFileObjectWriteRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void insertUploading(long id, String bucket, String objectKey, String originalName,
            String contentType, long sizeBytes, byte[] sha256, long actorUserId) {
        insertUploading(id, bucket, objectKey, originalName, contentType, sizeBytes, sha256,
                "PRODUCT_MEDIA", actorUserId);
    }

    @Override
    public void insertUploading(long id, String bucket, String objectKey, String originalName,
            String contentType, long sizeBytes, byte[] sha256, String bizType, long actorUserId) {
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'UPLOADING', ?)
                """, id, bucket, objectKey, originalName, contentType, sizeBytes, sha256,
                bizType, actorUserId);
    }

    @Override
    public boolean markActive(long id) {
        return jdbcTemplate.update("""
                UPDATE sys_file_object SET status = 'ACTIVE'
                WHERE id = ? AND status = 'UPLOADING' AND deleted_at IS NULL
                """, id) == 1;
    }

    @Override
    public boolean markFailed(long id) {
        return jdbcTemplate.update("""
                UPDATE sys_file_object SET status = 'FAILED'
                WHERE id = ? AND status = 'UPLOADING' AND deleted_at IS NULL
                """, id) == 1;
    }

    @Override
    public boolean markDeleted(long id) {
        return jdbcTemplate.update("""
                UPDATE sys_file_object SET status='DELETED', deleted_at=CURRENT_TIMESTAMP(3)
                 WHERE id=? AND status='ACTIVE' AND deleted_at IS NULL
                """, id) == 1;
    }
}
