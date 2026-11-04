package com.example.smartmall.knowledge.infrastructure;

import com.example.smartmall.knowledge.domain.KnowledgeIndexJobPage;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobQuery;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRepository;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobSummary;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRetryState;
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcKnowledgeIndexJobRepository implements KnowledgeIndexJobRepository {

    private static final String SOURCE_GUARD = """
            FROM ops_index_job j
            INNER JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
            INNER JOIN ai_knowledge_source s ON s.id = v.source_id
            WHERE j.job_type = 'KNOWLEDGE_INDEX' AND s.deleted_at IS NULL
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcKnowledgeIndexJobRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean mayManage(long actor) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL
                    AND r.role_code IN ('CUSTOMER_SERVICE','PRODUCT_OPERATOR','PLATFORM_ADMIN'))
                AND (SELECT COUNT(DISTINCT p.permission_code) FROM sys_user_role ur
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id
                  WHERE ur.user_id=? AND p.permission_code IN ('knowledge:manage'))=1
                """,Boolean.class,actor,actor));
    }

    @Override
    public void auditRetry(long actor,String trace,long jobId,int retryCount,LocalDateTime nextRetryAt) {
        jdbcTemplate.update("""
                INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,after_json)
                VALUES (?,?,?,(SELECT r.role_code FROM sys_user_role ur JOIN sys_role r ON r.id=ur.role_id
                  WHERE ur.user_id=? AND r.status='ACTIVE' AND r.role_code IN ('PLATFORM_ADMIN','PRODUCT_OPERATOR','CUSTOMER_SERVICE')
                  ORDER BY CASE r.role_code WHEN 'PLATFORM_ADMIN' THEN 0 WHEN 'PRODUCT_OPERATOR' THEN 1 ELSE 2 END LIMIT 1),
                  'KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED','KNOWLEDGE_INDEX_JOB',?,'SUCCESS',
                  JSON_OBJECT('status','RETRY_WAIT','retryCount',?,'nextRetryAt',?))
                """,IdWorker.getId(),trace,actor,actor,Long.toString(jobId),retryCount,nextRetryAt.toString());
    }

    @Override
    public KnowledgeIndexJobPage findPage(KnowledgeIndexJobQuery query) {
        List<Object> filters = new ArrayList<>();
        String where = SOURCE_GUARD;
        if (query.versionId() != null) {
            where += " AND j.knowledge_version_id = ?";
            filters.add(query.versionId());
        }
        if (query.status() != null) {
            where += " AND j.status = ?";
            filters.add(query.status());
        }
        if (query.stage() != null) {
            where += " AND j.stage = ?";
            filters.add(query.stage());
        }
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*) " + where,
                filters.toArray(), Long.class);

        List<Object> arguments = new ArrayList<>(filters);
        arguments.add(query.size());
        arguments.add((long) (query.page() - 1) * query.size());
        String sql = """
                SELECT j.id, j.job_no, j.knowledge_version_id, j.stage, j.status,
                       j.progress_percent, j.retry_count, j.max_retry,
                       j.error_code, j.error_message, j.started_at, j.finished_at,
                       j.created_at, j.updated_at
                """ + where + " ORDER BY j.created_at DESC, j.id DESC LIMIT ? OFFSET ?";
        List<KnowledgeIndexJobSummary> items = jdbcTemplate.query(sql,
                arguments.toArray(), (resultSet, rowNumber) -> mapSummary(resultSet));
        return new KnowledgeIndexJobPage(items, total == null ? 0 : total, query.page(), query.size());
    }

    @Override
    public KnowledgeIndexJobSummary findDetail(long jobId) {
        return jdbcTemplate.query("""
                SELECT j.id, j.job_no, j.knowledge_version_id, j.stage, j.status,
                       j.progress_percent, j.retry_count, j.max_retry,
                       j.error_code, j.error_message, j.started_at, j.finished_at,
                       j.created_at, j.updated_at
                  FROM ops_index_job j
                  INNER JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                  INNER JOIN ai_knowledge_source s ON s.id = v.source_id
                 WHERE j.id = ?
                   AND j.job_type = 'KNOWLEDGE_INDEX'
                   AND s.deleted_at IS NULL
                """, resultSet -> resultSet.next() ? mapSummary(resultSet) : null, jobId);
    }

    @Override
    public List<KnowledgeIndexJobClaim> claimBatch(String workerId, int limit,
            LocalDateTime now, LocalDateTime leaseUntil) {
        List<ClaimCandidate> candidates = jdbcTemplate.query("""
                SELECT j.id, j.job_no, j.knowledge_version_id, j.stage, j.status,
                       j.retry_count, j.max_retry
                  FROM ops_index_job j
                  INNER JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                  INNER JOIN ai_knowledge_source s ON s.id = v.source_id
                 WHERE j.job_type = 'KNOWLEDGE_INDEX'
                   AND s.deleted_at IS NULL
                   AND s.status = 'ENABLED'
                   AND v.status IN ('UPLOADED', 'PARSING', 'INDEXING', 'FAILED')
                   AND j.stage <> 'DONE'
                   AND (
                         j.status = 'PENDING'
                         OR (j.status = 'RETRY_WAIT'
                             AND (j.next_retry_at IS NULL OR j.next_retry_at <= ?))
                         OR (j.status = 'RUNNING'
                             AND (j.lease_until IS NULL OR j.lease_until <= ?))
                   )
                 ORDER BY j.id
                 LIMIT ?
                 FOR UPDATE SKIP LOCKED
                """, (resultSet, rowNumber) -> new ClaimCandidate(
                resultSet.getLong("id"),
                resultSet.getString("job_no"),
                resultSet.getLong("knowledge_version_id"),
                KnowledgeIndexStage.valueOf(resultSet.getString("stage")),
                resultSet.getString("status"), resultSet.getInt("retry_count"),
                resultSet.getInt("max_retry")), now, now, limit);

        List<KnowledgeIndexJobClaim> claims = new ArrayList<>(candidates.size());
        for (ClaimCandidate candidate : candidates) {
            int retryCount = candidate.retryCount();
            // RETRY_WAIT already consumed its retry when it was scheduled. An expired
            // RUNNING attempt did not report a failure, so reclaim must consume it here.
            if ("RUNNING".equals(candidate.status())) {
                if (retryCount >= candidate.maxRetry()) {
                    terminateExpiredLease(candidate, now);
                    continue;
                }
                retryCount++;
            }
            int updated = jdbcTemplate.update("""
                    UPDATE ops_index_job
                       SET status = 'RUNNING', retry_count = ?, next_retry_at = NULL,
                           lease_owner = ?,
                           lease_until = ?,
                           heartbeat_at = ?,
                           started_at = COALESCE(started_at, ?),
                           finished_at = NULL,
                           error_code = NULL,
                           error_message = NULL,
                           updated_at = ?
                     WHERE id = ?
                       AND job_type = 'KNOWLEDGE_INDEX'
                    """, retryCount, workerId, leaseUntil, now, now, now, candidate.id());
            if (updated == 1) {
                if (candidate.stage() != KnowledgeIndexStage.PENDING
                        && candidate.stage() != KnowledgeIndexStage.PARSE) {
                    jdbcTemplate.update("""
                            UPDATE ai_knowledge_version
                               SET status = 'INDEXING', error_code = NULL, error_message = NULL, updated_at = ?
                             WHERE id = ? AND status IN ('INDEXING', 'FAILED')
                            """, now, candidate.versionId());
                }
                claims.add(new KnowledgeIndexJobClaim(candidate.id(), candidate.jobNo(),
                        candidate.versionId(), candidate.stage(), retryCount, leaseUntil));
            }
        }
        return List.copyOf(claims);
    }

    private void terminateExpiredLease(ClaimCandidate candidate, LocalDateTime now) {
        String code = "KNOWLEDGE_LEASE_EXPIRED";
        String message = "Knowledge index worker lease expired and the retry budget is exhausted.";
        // The candidate is locked by claimBatch's caller transaction. One joined write
        // also keeps the terminal job/version consistent if either row rejects a write.
        int updated = jdbcTemplate.update("""
                UPDATE ops_index_job j
                JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                SET j.status = 'FAILED', j.error_code = ?, j.error_message = ?,
                    j.finished_at = ?, j.updated_at = ?, j.next_retry_at = NULL,
                    j.lease_owner = NULL, j.lease_until = NULL, j.heartbeat_at = NULL,
                    v.status = 'FAILED', v.error_code = ?, v.error_message = ?, v.updated_at = ?
                WHERE j.id = ? AND v.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                  AND j.status = 'RUNNING' AND (j.lease_until IS NULL OR j.lease_until <= ?)
                  AND j.retry_count >= j.max_retry
                  AND v.status IN ('UPLOADED', 'PARSING', 'INDEXING', 'FAILED')
                """, code, message, now, now, code, message, now,
                candidate.id(), candidate.versionId(), now);
        if (updated == 0) {
            throw new IllegalStateException("Expired knowledge index lease could not be terminated.");
        }
    }

    @Override
    public boolean heartbeat(long jobId, String workerId, LocalDateTime now, LocalDateTime leaseUntil) {
        return jdbcTemplate.update("""
                UPDATE ops_index_job
                   SET lease_until = ?, heartbeat_at = ?, updated_at = ?
                 WHERE id = ?
                   AND job_type = 'KNOWLEDGE_INDEX'
                   AND status = 'RUNNING'
                   AND lease_owner = ?
                   AND lease_until > ?
                """, leaseUntil, now, now, jobId, workerId, now) == 1;
    }

    @Override
    public boolean advanceStage(long jobId, String workerId,
            com.example.smartmall.knowledge.domain.KnowledgeIndexStage expectedStage,
            com.example.smartmall.knowledge.domain.KnowledgeIndexStage nextStage,
            int progressPercent, LocalDateTime now) {
        return jdbcTemplate.update("""
                UPDATE ops_index_job
                   SET stage = ?, progress_percent = ?, updated_at = CURRENT_TIMESTAMP(3)
                 WHERE id = ?
                   AND job_type = 'KNOWLEDGE_INDEX'
                   AND status = 'RUNNING'
                   AND lease_owner = ?
                   AND lease_until > ?
                   AND stage = ?
                   AND finished_at IS NULL
                """, nextStage.name(), progressPercent, jobId, workerId, now,
                expectedStage.name()) == 1;
    }

    @Override
    public KnowledgeIndexJobRetryState findRetryState(long jobId) {
        return jdbcTemplate.query("""
                SELECT j.status, j.retry_count, j.max_retry
                  FROM ops_index_job j
                  INNER JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                  INNER JOIN ai_knowledge_source s ON s.id = v.source_id
                 WHERE j.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                   AND s.deleted_at IS NULL
                """, resultSet -> resultSet.next()
                ? new KnowledgeIndexJobRetryState(
                        resultSet.getString("status"),
                        resultSet.getInt("retry_count"),
                        resultSet.getInt("max_retry"))
                : null, jobId);
    }

    @Override
    public boolean scheduleRetry(long jobId, int expectedRetryCount, LocalDateTime nextRetryAt) {
        return jdbcTemplate.update("""
                UPDATE ops_index_job j
                  JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                  JOIN ai_knowledge_source s ON s.id = v.source_id
                   SET j.status = 'RETRY_WAIT', j.retry_count = j.retry_count + 1,
                       j.next_retry_at = ?, j.error_code = NULL, j.error_message = NULL,
                       j.finished_at = NULL, j.lease_owner = NULL,
                       j.lease_until = NULL, j.heartbeat_at = NULL,
                       j.updated_at = CURRENT_TIMESTAMP(3)
                 WHERE j.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                   AND j.status = 'FAILED' AND j.retry_count = ?
                   AND j.retry_count < j.max_retry AND j.stage <> 'DONE'
                   AND s.deleted_at IS NULL AND s.status = 'ENABLED'
                   AND v.status IN ('UPLOADED', 'PARSING', 'INDEXING', 'FAILED')
                """, nextRetryAt, jobId, expectedRetryCount) == 1;
    }

    private static KnowledgeIndexJobSummary mapSummary(java.sql.ResultSet resultSet)
            throws java.sql.SQLException {
        return new KnowledgeIndexJobSummary(
                resultSet.getLong("id"),
                resultSet.getString("job_no"),
                resultSet.getLong("knowledge_version_id"),
                resultSet.getString("stage"),
                resultSet.getString("status"),
                resultSet.getInt("progress_percent"),
                resultSet.getInt("retry_count"),
                resultSet.getInt("max_retry"),
                resultSet.getString("error_code"),
                resultSet.getString("error_message"),
                toLocalDateTime(resultSet.getTimestamp("started_at")),
                toLocalDateTime(resultSet.getTimestamp("finished_at")),
                toLocalDateTime(resultSet.getTimestamp("created_at")),
                toLocalDateTime(resultSet.getTimestamp("updated_at")));
    }

    private static java.time.LocalDateTime toLocalDateTime(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }

    private record ClaimCandidate(long id, String jobNo, long versionId,
            KnowledgeIndexStage stage, String status, int retryCount, int maxRetry) {
    }
}
