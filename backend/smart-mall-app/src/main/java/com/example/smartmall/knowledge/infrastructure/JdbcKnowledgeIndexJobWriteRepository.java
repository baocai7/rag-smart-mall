package com.example.smartmall.knowledge.infrastructure;

import com.example.smartmall.knowledge.domain.KnowledgeIndexJobWriteRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcKnowledgeIndexJobWriteRepository implements KnowledgeIndexJobWriteRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcKnowledgeIndexJobWriteRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public long insert(long id, String jobNo, byte[] idempotencyKey, long versionId, long requestedBy) {
        jdbcTemplate.update("""
                INSERT INTO ops_index_job
                    (id, job_no, idempotency_key, job_type, knowledge_version_id,
                     stage, status, requested_by)
                VALUES (?, ?, ?, 'KNOWLEDGE_INDEX', ?, 'PENDING', 'PENDING', ?)
                """, id, jobNo, idempotencyKey, versionId, requestedBy);
        return id;
    }
}
