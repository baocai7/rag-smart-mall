package com.example.smartmall.knowledge.infrastructure;

import com.example.smartmall.knowledge.domain.KnowledgeVersionFile;
import com.example.smartmall.knowledge.domain.KnowledgeVersionFileRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcKnowledgeVersionFileRepository implements KnowledgeVersionFileRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcKnowledgeVersionFileRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<KnowledgeVersionFile> findActiveFile(long versionId) {
        List<KnowledgeVersionFile> rows = jdbcTemplate.query("""
                SELECT v.id, f.bucket, f.object_key, f.original_name, f.size_bytes, f.sha256
                FROM ai_knowledge_version v
                JOIN ai_knowledge_source s ON s.id = v.source_id
                JOIN sys_file_object f ON f.id = v.file_id
                WHERE v.id = ?
                  AND s.deleted_at IS NULL
                  AND f.biz_type = 'KNOWLEDGE'
                  AND f.status = 'ACTIVE'
                  AND f.deleted_at IS NULL
                  AND v.content_hash = f.sha256
                """, (resultSet, rowNumber) -> new KnowledgeVersionFile(
                resultSet.getLong("id"),
                resultSet.getString("bucket"),
                resultSet.getString("object_key"),
                resultSet.getString("original_name"),
                resultSet.getLong("size_bytes"),
                resultSet.getBytes("sha256")), versionId);
        return rows.stream().findFirst();
    }
}
