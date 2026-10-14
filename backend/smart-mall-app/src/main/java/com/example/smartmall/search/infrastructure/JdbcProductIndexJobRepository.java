package com.example.smartmall.search.infrastructure;

import com.example.smartmall.search.domain.ProductIndexJobPage;
import com.example.smartmall.search.domain.ProductIndexJobQuery;
import com.example.smartmall.search.domain.ProductIndexJobRepository;
import com.example.smartmall.search.domain.ProductIndexJobRetryState;
import com.example.smartmall.search.domain.ProductIndexJobSummary;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcProductIndexJobRepository implements ProductIndexJobRepository {

    private static final String PRODUCT_GUARD = """
            FROM ops_index_job j
            LEFT JOIN ops_outbox_event e ON e.id = j.outbox_event_id
            WHERE j.job_type IN ('PRODUCT_UPSERT', 'PRODUCT_DELETE')
            """;

    private final JdbcTemplate jdbc;

    public JdbcProductIndexJobRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public ProductIndexJobPage findPage(ProductIndexJobQuery query) {
        List<Object> filters = new ArrayList<>();
        String where = PRODUCT_GUARD;
        if (query.productId() != null) {
            where += " AND j.product_id = ?";
            filters.add(query.productId());
        }
        if (query.jobType() != null) {
            where += " AND j.job_type = ?";
            filters.add(query.jobType());
        }
        if (query.status() != null) {
            where += " AND j.status = ?";
            filters.add(query.status());
        }
        if (query.stage() != null) {
            where += " AND j.stage = ?";
            filters.add(query.stage());
        }

        Long total = jdbc.queryForObject("SELECT COUNT(*) " + where,
                filters.toArray(), Long.class);
        List<Object> arguments = new ArrayList<>(filters);
        arguments.add(query.size());
        arguments.add((long) (query.page() - 1) * query.size());
        String sql = """
                SELECT j.id, j.job_no, j.job_type, j.product_id, j.outbox_event_id,
                       j.stage, j.status, j.progress_percent, j.retry_count, j.max_retry,
                       j.target_version, j.error_code, j.error_message, j.started_at, j.finished_at,
                       j.created_at, j.updated_at
                """ + where + " ORDER BY j.created_at DESC, j.id DESC LIMIT ? OFFSET ?";
        List<ProductIndexJobSummary> items = jdbc.query(sql, arguments.toArray(),
                (resultSet, rowNumber) -> mapSummary(resultSet));
        return new ProductIndexJobPage(items, total == null ? 0 : total, query.page(), query.size());
    }

    @Override
    public ProductIndexJobSummary findDetail(long jobId) {
        return jdbc.query("""
                SELECT j.id, j.job_no, j.job_type, j.product_id, j.outbox_event_id,
                       j.stage, j.status, j.progress_percent, j.retry_count, j.max_retry,
                       j.target_version, j.error_code, j.error_message, j.started_at, j.finished_at,
                       j.created_at, j.updated_at
                """ + PRODUCT_GUARD + " AND j.id = ?", resultSet ->
                resultSet.next() ? mapSummary(resultSet) : null, jobId);
    }

    @Override
    public ProductIndexJobRetryState findRetryState(long jobId) {
        return jdbc.query("""
                SELECT j.status, j.retry_count, j.max_retry, e.status AS outbox_status
                """ + PRODUCT_GUARD + " AND j.id = ?", resultSet -> resultSet.next()
                ? new ProductIndexJobRetryState(
                        resultSet.getString("status"),
                        resultSet.getInt("retry_count"),
                        resultSet.getInt("max_retry"),
                        resultSet.getString("outbox_status"))
                : null, jobId);
    }

    @Override
    public boolean scheduleRetry(long jobId, int expectedRetryCount, LocalDateTime nextRetryAt) {
        List<RetryTarget> targets = jdbc.query("""
                SELECT j.outbox_event_id, j.job_type, j.product_id, j.target_version,
                       e.aggregate_type, e.aggregate_id, e.aggregate_version,
                       e.status AS outbox_status, e.event_type,
                       e.retry_count AS outbox_retry_count
                  FROM ops_index_job j
                  LEFT JOIN ops_outbox_event e ON e.id = j.outbox_event_id
                 WHERE j.id = ?
                 FOR UPDATE
                """, (resultSet, rowNumber) -> new RetryTarget(
                resultSet.getObject("outbox_event_id", Long.class),
                resultSet.getString("job_type"),
                resultSet.getObject("product_id", Long.class),
                resultSet.getObject("target_version", Long.class),
                resultSet.getString("aggregate_type"),
                resultSet.getObject("aggregate_id", Long.class),
                resultSet.getObject("aggregate_version", Long.class),
                resultSet.getString("outbox_status"),
                resultSet.getString("event_type"),
                resultSet.getInt("outbox_retry_count")), jobId);
        if (targets.isEmpty()) {
            return false;
        }
        RetryTarget target = targets.getFirst();
        if (target.outboxEventId() == null
                || !"PRODUCT".equals(target.outboxAggregateType())
                || !"DEAD".equals(target.outboxStatus())
                || !Objects.equals(target.eventType(), target.jobType())
                || !Objects.equals(target.productId(), target.aggregateId())
                || !Objects.equals(target.targetVersion(), target.aggregateVersion())
                || target.outboxRetryCount() != expectedRetryCount) {
            return false;
        }
        int updatedJob = jdbc.update("""
                UPDATE ops_index_job
                   SET status = 'RETRY_WAIT',
                       retry_count = retry_count + 1,
                       next_retry_at = ?,
                       error_code = NULL,
                       error_message = NULL,
                       finished_at = NULL,
                       lease_owner = NULL,
                       lease_until = NULL,
                       heartbeat_at = NULL,
                       updated_at = CURRENT_TIMESTAMP(3)
                 WHERE id = ?
                   AND job_type IN ('PRODUCT_UPSERT', 'PRODUCT_DELETE')
                   AND status = 'FAILED'
                   AND retry_count = ?
                   AND retry_count < max_retry
                """, nextRetryAt, jobId, expectedRetryCount);
        if (updatedJob != 1) {
            return false;
        }

        // Keep the job and its outbox event in the same transaction. If this
        // second CAS misses, the service transaction rolls back the job update.
        int updatedOutbox = jdbc.update("""
                UPDATE ops_outbox_event
                   SET status = 'RETRY_WAIT',
                       retry_count = retry_count + 1,
                       next_attempt_at = ?,
                       processed_at = NULL,
                       last_error = NULL,
                       lease_owner = NULL,
                       lease_token = NULL,
                       lease_until = NULL,
                       heartbeat_at = NULL,
                       updated_at = CURRENT_TIMESTAMP(3)
                 WHERE id = ?
                   AND aggregate_type = 'PRODUCT'
                   AND status = 'DEAD'
                   AND retry_count = ?
                """, nextRetryAt, target.outboxEventId(), expectedRetryCount);
        return updatedOutbox == 1;
    }

    private static ProductIndexJobSummary mapSummary(java.sql.ResultSet resultSet)
            throws java.sql.SQLException {
        long productId = resultSet.getLong("product_id");
        long outboxEventId = resultSet.getLong("outbox_event_id");
        boolean outboxEventIdWasNull = resultSet.wasNull();
        long targetVersion = resultSet.getLong("target_version");
        boolean targetVersionWasNull = resultSet.wasNull();
        return new ProductIndexJobSummary(
                resultSet.getLong("id"),
                resultSet.getString("job_no"),
                resultSet.getString("job_type"),
                productId,
                outboxEventIdWasNull ? null : outboxEventId,
                resultSet.getString("stage"),
                resultSet.getString("status"),
                resultSet.getInt("progress_percent"),
                resultSet.getInt("retry_count"),
                resultSet.getInt("max_retry"),
                targetVersionWasNull ? null : targetVersion,
                resultSet.getString("error_code"),
                resultSet.getString("error_message"),
                toLocalDateTime(resultSet.getTimestamp("started_at")),
                toLocalDateTime(resultSet.getTimestamp("finished_at")),
                toLocalDateTime(resultSet.getTimestamp("created_at")),
                toLocalDateTime(resultSet.getTimestamp("updated_at")));
    }

    private static LocalDateTime toLocalDateTime(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }

    private record RetryTarget(Long outboxEventId, String jobType, Long productId,
            Long targetVersion, String outboxAggregateType, Long aggregateId,
            Long aggregateVersion, String outboxStatus, String eventType,
            int outboxRetryCount) {
    }
}
