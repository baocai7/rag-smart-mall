package com.example.smartmall.knowledge.infrastructure;

import com.example.smartmall.knowledge.domain.KnowledgeVersionWriteRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcKnowledgeVersionWriteRepository implements KnowledgeVersionWriteRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcKnowledgeVersionWriteRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean sourceAvailable(long sourceId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ai_knowledge_source WHERE id = ? AND deleted_at IS NULL",
                Integer.class,
                sourceId);
        return count != null && count == 1;
    }

    @Override
    public boolean contentHashExists(long sourceId, byte[] contentHash) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ai_knowledge_version WHERE source_id = ? AND content_hash = ?",
                Integer.class,
                sourceId,
                contentHash);
        return count != null && count > 0;
    }

    @Override
    public int nextVersionNo(long sourceId) {
        Integer maximum = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(version_no), 0) FROM ai_knowledge_version WHERE source_id = ?",
                Integer.class,
                sourceId);
        return (maximum == null ? 0 : maximum) + 1;
    }

    @Override
    public void insert(long id, long sourceId, int versionNo, long fileId, byte[] contentHash) {
        jdbcTemplate.update("""
                INSERT INTO ai_knowledge_version
                    (id, source_id, version_no, file_id, content_hash, status)
                VALUES (?, ?, ?, ?, ?, 'UPLOADED')
                """, id, sourceId, versionNo, fileId, contentHash);
    }
}
