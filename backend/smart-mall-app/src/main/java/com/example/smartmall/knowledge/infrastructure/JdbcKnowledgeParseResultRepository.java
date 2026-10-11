package com.example.smartmall.knowledge.infrastructure;

import com.example.smartmall.knowledge.domain.KnowledgeParseResultRepository;
import java.time.LocalDateTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcKnowledgeParseResultRepository implements KnowledgeParseResultRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcKnowledgeParseResultRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean markParsing(long jobId, long versionId, String workerId, LocalDateTime now) {
        return jdbcTemplate.update("""
                UPDATE ai_knowledge_version v
                INNER JOIN ops_index_job j ON j.knowledge_version_id = v.id
                   SET v.status = 'PARSING', v.error_code = NULL, v.error_message = NULL,
                       v.updated_at = ?, j.stage = 'PARSE', j.progress_percent = 15,
                       j.updated_at = ?
                 WHERE j.id = ? AND v.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                   AND j.status = 'RUNNING' AND j.stage IN ('PENDING', 'PARSE')
                   AND j.lease_owner = ? AND j.lease_until > ?
                   AND v.status IN ('UPLOADED', 'PARSING', 'FAILED')
                """, now, now, jobId, versionId, workerId, now) > 0;
    }

    @Override
    public boolean recordSuccess(long jobId, long versionId, String workerId, String parserVersion,
            int pageCount, int charCount, LocalDateTime now) {
        return jdbcTemplate.update("""
                UPDATE ai_knowledge_version v
                INNER JOIN ops_index_job j ON j.knowledge_version_id = v.id
                   SET v.status = 'INDEXING', v.parser_version = ?, v.page_count = ?,
                       v.char_count = ?, v.error_code = NULL, v.error_message = NULL,
                       v.updated_at = ?, j.stage = 'SPLIT', j.progress_percent = 30,
                       j.updated_at = ?
                 WHERE j.id = ? AND v.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                   AND j.status = 'RUNNING' AND j.stage = 'PARSE'
                   AND j.lease_owner = ? AND j.lease_until > ?
                   AND v.status = 'PARSING'
                """, parserVersion, pageCount, charCount, now, now,
                jobId, versionId, workerId, now) > 0;
    }

    @Override
    public boolean recordNeedsReview(long jobId, long versionId, String workerId, String errorCode,
            String errorMessage, String parserVersion, int pageCount, int charCount,
            LocalDateTime now) {
        return jdbcTemplate.update("""
                UPDATE ai_knowledge_version v
                INNER JOIN ops_index_job j ON j.knowledge_version_id = v.id
                   SET v.status = 'NEEDS_REVIEW', v.parser_version = ?, v.page_count = ?,
                       v.char_count = ?, v.error_code = ?, v.error_message = ?,
                       v.updated_at = ?, j.status = 'CANCELLED',
                       j.error_code = ?, j.error_message = ?,
                       j.lease_owner = NULL, j.lease_until = NULL,
                       j.finished_at = ?, j.updated_at = ?
                 WHERE j.id = ? AND v.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                   AND j.status = 'RUNNING' AND j.stage = 'PARSE'
                   AND j.lease_owner = ? AND j.lease_until > ?
                   AND v.status = 'PARSING'
                """, parserVersion, pageCount, charCount, errorCode, errorMessage, now,
                errorCode, errorMessage, now, now,
                jobId, versionId, workerId, now) > 0;
    }

    @Override
    public boolean recordFailure(long jobId, long versionId, String workerId, String errorCode,
            String errorMessage, LocalDateTime now) {
        return jdbcTemplate.update("""
                UPDATE ai_knowledge_version v
                INNER JOIN ops_index_job j ON j.knowledge_version_id = v.id
                   SET v.status = 'FAILED', v.error_code = ?, v.error_message = ?,
                       v.updated_at = ?, j.status = 'FAILED',
                       j.error_code = ?, j.error_message = ?,
                       j.lease_owner = NULL, j.lease_until = NULL,
                       j.finished_at = ?, j.updated_at = ?
                 WHERE j.id = ? AND v.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                   AND j.status = 'RUNNING' AND j.stage = 'PARSE'
                   AND j.lease_owner = ? AND j.lease_until > ?
                   AND v.status = 'PARSING'
                """, errorCode, errorMessage, now, errorCode, errorMessage, now, now,
                jobId, versionId, workerId, now) > 0;
    }
}
