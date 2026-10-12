package com.example.smartmall.search.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.search.domain.ProductIndexFailure;
import com.example.smartmall.search.domain.ProductOutboxClaim;
import com.example.smartmall.search.domain.ProductOutboxRepository;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Product-only dispatcher. Event and job transitions commit or roll back together. */
@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class JdbcProductOutboxRepository implements ProductOutboxRepository {
    private final JdbcTemplate jdbc;
    private final TraceIdGenerator jobNumbers = new TraceIdGenerator();

    public JdbcProductOutboxRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<ProductOutboxClaim> claimBatch(String workerId, int limit, int maxRetries,
            LocalDateTime now, LocalDateTime leaseUntil) {
        List<Candidate> candidates = jdbc.query("""
                SELECT id, event_id, aggregate_id, aggregate_version, event_type, status, retry_count
                FROM ops_outbox_event
                WHERE aggregate_type = 'PRODUCT'
                  AND event_type IN ('PRODUCT_UPSERT', 'PRODUCT_DELETE')
                  AND (status = 'NEW'
                    OR (status = 'RETRY_WAIT' AND next_attempt_at <= ?)
                    OR (status = 'PROCESSING' AND (lease_until IS NULL OR lease_until <= ?)))
                ORDER BY id LIMIT ? FOR UPDATE SKIP LOCKED
                """, (rs, row) -> new Candidate(rs.getLong("id"), rs.getString("event_id"),
                rs.getLong("aggregate_id"), rs.getLong("aggregate_version"), rs.getString("event_type"),
                rs.getString("status"), rs.getInt("retry_count")), now, now, limit);
        List<ProductOutboxClaim> claims = new ArrayList<>();
        for (Candidate candidate : candidates) {
            Job job = findOrCreateJob(candidate, maxRetries, now);
            int retryCount = candidate.retryCount();
            if ("PROCESSING".equals(candidate.status())) {
                if (retryCount >= job.maxRetry()) {
                    terminal(candidate.id(), job.id(), retryCount, ProductIndexFailure.LEASE_EXPIRED, now);
                    continue;
                }
                retryCount++;
            }
            String token = UUID.randomUUID().toString();
            requireOne(jdbc.update("""
                    UPDATE ops_outbox_event SET status = 'PROCESSING', retry_count = ?,
                      lease_owner = ?, lease_token = ?, lease_until = ?, heartbeat_at = ?,
                      processed_at = NULL, last_error = NULL, updated_at = ? WHERE id = ?
                    """, retryCount, workerId, token, leaseUntil, now, now, candidate.id()));
            requireOne(jdbc.update("""
                    UPDATE ops_index_job SET status = 'RUNNING', retry_count = ?,
                      stage = 'PENDING', progress_percent = 0, next_retry_at = NULL,
                      lease_owner = ?, lease_until = ?, heartbeat_at = ?,
                      started_at = COALESCE(started_at, ?), finished_at = NULL,
                      error_code = NULL, error_message = NULL, updated_at = ? WHERE id = ?
                    """, retryCount, workerId, leaseUntil, now, now, now, job.id()));
            claims.add(new ProductOutboxClaim(candidate.id(), candidate.eventId(), job.id(),
                    candidate.productId(), candidate.version(), candidate.eventType(), retryCount, token, leaseUntil));
        }
        return List.copyOf(claims);
    }

    @Override
    public boolean heartbeat(ProductOutboxClaim claim, String workerId,
            LocalDateTime now, LocalDateTime leaseUntil) {
        if (!owns(claim, workerId, now)) { return false; }
        requireOne(jdbc.update("""
                UPDATE ops_outbox_event SET lease_until = ?, heartbeat_at = ?, updated_at = ? WHERE id = ?
                """, leaseUntil, now, now, claim.outboxId()));
        requireOne(jdbc.update("""
                UPDATE ops_index_job SET lease_until = ?, heartbeat_at = ?, updated_at = ? WHERE id = ?
                """, leaseUntil, now, now, claim.jobId()));
        return true;
    }

    @Override
    public boolean fail(ProductOutboxClaim claim, String workerId, ProductIndexFailure failure,
            LocalDateTime now, LocalDateTime nextAttemptAt) {
        if (!owns(claim, workerId, now)) { return false; }
        int maxRetry = jdbc.queryForObject("SELECT max_retry FROM ops_index_job WHERE id = ?",
                Integer.class, claim.jobId());
        if (!failure.retryable() || claim.retryCount() >= maxRetry) {
            terminal(claim.outboxId(), claim.jobId(), claim.retryCount(), failure, now);
        } else {
            requireOne(jdbc.update("""
                    UPDATE ops_outbox_event SET status = 'RETRY_WAIT', retry_count = retry_count + 1,
                      next_attempt_at = ?, last_error = ?, lease_owner = NULL, lease_token = NULL,
                      lease_until = NULL, heartbeat_at = NULL, updated_at = ? WHERE id = ?
                    """, nextAttemptAt, failure.name(), now, claim.outboxId()));
            requireOne(jdbc.update("""
                    UPDATE ops_index_job SET status = 'RETRY_WAIT', retry_count = retry_count + 1,
                      next_retry_at = ?, error_code = ?, error_message = NULL,
                      lease_owner = NULL, lease_until = NULL, heartbeat_at = NULL, updated_at = ? WHERE id = ?
                    """, nextAttemptAt, failure.name(), now, claim.jobId()));
        }
        return true;
    }

    private boolean owns(ProductOutboxClaim claim, String workerId, LocalDateTime now) {
        return !jdbc.query("""
                SELECT e.id FROM ops_outbox_event e
                JOIN ops_index_job j ON j.outbox_event_id = e.id
                WHERE e.id = ? AND e.aggregate_type = 'PRODUCT'
                  AND e.status = 'PROCESSING' AND e.lease_owner = ? AND e.lease_token = ?
                  AND e.lease_until > ? AND e.retry_count = ?
                  AND j.id = ? AND j.status = 'RUNNING' AND j.lease_owner = ? AND j.lease_until > ?
                  AND j.job_type = e.event_type AND j.product_id = e.aggregate_id
                  AND j.target_version = e.aggregate_version AND j.retry_count = e.retry_count
                  AND e.aggregate_id = ? AND e.aggregate_version = ? AND e.event_type = ?
                FOR UPDATE
                """, (rs, row) -> rs.getLong(1), claim.outboxId(), workerId, claim.leaseToken(),
                now, claim.retryCount(), claim.jobId(), workerId, now,
                claim.productId(), claim.aggregateVersion(), claim.eventType()).isEmpty();
    }

    @Override
    public boolean lockOwnedClaim(ProductOutboxClaim claim, String workerId, LocalDateTime now) {
        return owns(claim, workerId, now);
    }

    @Override
    public boolean complete(ProductOutboxClaim claim, String workerId, LocalDateTime now) {
        if (!owns(claim, workerId, now)) { return false; }
        requireOne(jdbc.update("""
                UPDATE ops_outbox_event SET status = 'PUBLISHED', processed_at = ?, last_error = NULL,
                  lease_owner = NULL, lease_token = NULL, lease_until = NULL, heartbeat_at = NULL,
                  updated_at = ? WHERE id = ?
                """, now, now, claim.outboxId()));
        requireOne(jdbc.update("""
                UPDATE ops_index_job SET status = 'SUCCEEDED', stage = 'DONE', progress_percent = 100,
                  finished_at = ?, next_retry_at = NULL, error_code = NULL, error_message = NULL,
                  lease_owner = NULL, lease_until = NULL, heartbeat_at = NULL, updated_at = ? WHERE id = ?
                """, now, now, claim.jobId()));
        return true;
    }

    private Job findOrCreateJob(Candidate candidate, int maxRetries, LocalDateTime now) {
        List<Job> jobs = jdbc.query("""
                SELECT id, max_retry FROM ops_index_job
                WHERE idempotency_key = UNHEX(SHA2(CONCAT('product-outbox:', ?), 256))
                  AND outbox_event_id = ? AND job_type = ? AND product_id = ? AND target_version = ?
                FOR UPDATE
                """, (rs, row) -> new Job(rs.getLong("id"), rs.getInt("max_retry")),
                candidate.eventId(), candidate.id(), candidate.eventType(), candidate.productId(), candidate.version());
        if (!jobs.isEmpty()) { return jobs.getFirst(); }
        long jobId = IdWorker.getId();
        requireOne(jdbc.update("""
                INSERT INTO ops_index_job
                  (id, job_no, idempotency_key, job_type, product_id, outbox_event_id,
                   target_version, retry_count, max_retry, created_at, updated_at)
                VALUES (?, ?, UNHEX(SHA2(CONCAT('product-outbox:', ?), 256)), ?, ?, ?, ?, ?, ?, ?, ?)
                """, jobId, "PI-" + jobNumbers.next(), candidate.eventId(), candidate.eventType(),
                candidate.productId(), candidate.id(), candidate.version(), candidate.retryCount(),
                maxRetries, now, now));
        return new Job(jobId, maxRetries);
    }

    private void terminal(long outboxId, long jobId, int retryCount,
            ProductIndexFailure failure, LocalDateTime now) {
        requireOne(jdbc.update("""
                UPDATE ops_outbox_event SET status = 'DEAD', last_error = ?, retry_count = ?,
                  processed_at = ?, lease_owner = NULL, lease_token = NULL, lease_until = NULL,
                  heartbeat_at = NULL, updated_at = ? WHERE id = ?
                """, failure.name(), retryCount, now, now, outboxId));
        requireOne(jdbc.update("""
                UPDATE ops_index_job SET status = 'FAILED', error_code = ?, error_message = NULL,
                  retry_count = ?, finished_at = ?, lease_owner = NULL, lease_until = NULL,
                  heartbeat_at = NULL, updated_at = ? WHERE id = ?
                """, failure.name(), retryCount, now, now, jobId));
    }

    private void requireOne(int count) {
        if (count != 1) { throw new IllegalStateException("Product outbox and index job transition failed."); }
    }

    private record Candidate(long id, String eventId, long productId, long version,
            String eventType, String status, int retryCount) { }

    private record Job(long id, int maxRetry) { }
}
