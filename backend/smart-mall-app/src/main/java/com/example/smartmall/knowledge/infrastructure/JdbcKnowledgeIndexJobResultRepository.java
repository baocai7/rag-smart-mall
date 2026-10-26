package com.example.smartmall.knowledge.infrastructure;

import com.example.smartmall.knowledge.domain.KnowledgeIndexJobResultRepository;
import java.time.LocalDateTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class JdbcKnowledgeIndexJobResultRepository implements KnowledgeIndexJobResultRepository {
    private final JdbcTemplate jdbc;

    public JdbcKnowledgeIndexJobResultRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean lockOwnedVerification(long jobId, long versionId, long sourceId,
            String workerId, LocalDateTime now) {
        if (!lockSourceForVersion(versionId, sourceId, true)) return false;
        return !jdbc.query("""
                SELECT j.id FROM ops_index_job j
                JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                JOIN ai_knowledge_source s ON s.id = v.source_id
                WHERE j.id = ? AND v.id = ? AND s.id = ?
                  AND j.job_type = 'KNOWLEDGE_INDEX' AND j.status = 'RUNNING'
                  AND j.stage IN ('VERIFY', 'SWITCH_ALIAS') AND j.finished_at IS NULL
                  AND j.lease_owner = ? AND j.lease_until > ?
                  AND v.status = 'INDEXING' AND s.status = 'ENABLED' AND s.deleted_at IS NULL
                FOR UPDATE
                """, (rs, row) -> rs.getLong(1), jobId, versionId, sourceId, workerId, now).isEmpty();
    }

    @Override
    public boolean succeed(long jobId, long versionId, String workerId, int indexVersion, LocalDateTime now) {
        if (!lockSourceForVersion(versionId, null, true)) return false;
        return jdbc.update("""
                UPDATE ops_index_job j
                JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                JOIN ai_knowledge_source s ON s.id = v.source_id
                SET j.status = 'SUCCEEDED', j.stage = 'DONE', j.progress_percent = 100,
                    j.target_version = ?, j.error_code = NULL, j.error_message = NULL,
                    j.lease_owner = NULL, j.lease_until = NULL, j.next_retry_at = NULL,
                    j.finished_at = ?, j.updated_at = ?
                WHERE j.id = ? AND v.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                  AND j.status = 'RUNNING' AND j.stage = 'SWITCH_ALIAS'
                  AND j.lease_owner = ? AND j.lease_until > ? AND j.finished_at IS NULL
                  AND v.status = 'INDEXING' AND v.chunk_count > 0
                  AND s.status = 'ENABLED' AND s.deleted_at IS NULL
                  AND (SELECT COUNT(*) FROM ai_knowledge_chunk c
                       WHERE c.knowledge_version_id = v.id AND c.source_id = v.source_id
                         AND c.status = 'INDEXED') = v.chunk_count
                """, indexVersion, now, now, jobId, versionId, workerId, now) == 1;
    }

    @Override
    public boolean fail(long jobId, long versionId, String workerId, String errorCode,
            String message, LocalDateTime now) {
        if (!lockSourceForVersion(versionId, null, false)) return false;
        return jdbc.update("""
                UPDATE ops_index_job j
                JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                SET j.status = 'FAILED', j.error_code = ?, j.error_message = ?,
                    j.finished_at = ?, j.updated_at = ?, j.lease_owner = NULL, j.lease_until = NULL,
                    j.next_retry_at = NULL,
                    v.status = 'FAILED', v.error_code = ?, v.error_message = ?, v.updated_at = ?
                WHERE j.id = ? AND v.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                  AND j.status = 'RUNNING' AND j.lease_owner = ? AND j.lease_until > ?
                  AND j.finished_at IS NULL AND v.status IN ('UPLOADED', 'PARSING', 'INDEXING', 'FAILED')
                """, errorCode, message, now, now, errorCode, message, now,
                jobId, versionId, workerId, now) > 0;
    }

    @Override
    public boolean scheduleDependencyRetry(long jobId, long versionId, String workerId, int expectedRetryCount,
            String errorCode, String message, LocalDateTime now, LocalDateTime nextRetryAt) {
        if (!lockSourceForVersion(versionId, null, true)) return false;
        return jdbc.update("""
                UPDATE ops_index_job j
                JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                SET j.status = 'RETRY_WAIT', j.retry_count = ?, j.next_retry_at = ?,
                    j.error_code = ?, j.error_message = ?, j.finished_at = NULL,
                    j.updated_at = ?, j.lease_owner = NULL, j.lease_until = NULL,
                    v.status = 'FAILED', v.error_code = ?, v.error_message = ?, v.updated_at = ?
                WHERE j.id = ? AND v.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                  AND j.status = 'RUNNING' AND j.lease_owner = ? AND j.lease_until > ?
                  AND j.finished_at IS NULL AND j.retry_count = ? AND j.retry_count < j.max_retry
                  AND v.status IN ('UPLOADED', 'PARSING', 'INDEXING', 'FAILED')
                """, expectedRetryCount + 1, nextRetryAt, errorCode, message, now,
                errorCode, message, now, jobId, versionId, workerId, now, expectedRetryCount) > 0;
    }

    private boolean lockSourceForVersion(long versionId, Long expectedSourceId, boolean requireEnabled) {
        var sources = jdbc.query("SELECT source_id FROM ai_knowledge_version WHERE id = ?",
                (rs, row) -> rs.getLong(1), versionId);
        if (sources.isEmpty() || (expectedSourceId != null && !expectedSourceId.equals(sources.getFirst()))) return false;
        String enabled = requireEnabled ? " AND status = 'ENABLED'" : "";
        return !jdbc.query("SELECT id FROM ai_knowledge_source WHERE id = ? AND deleted_at IS NULL"
                + enabled + " FOR UPDATE", (rs, row) -> rs.getLong(1), sources.getFirst()).isEmpty();
    }
}
