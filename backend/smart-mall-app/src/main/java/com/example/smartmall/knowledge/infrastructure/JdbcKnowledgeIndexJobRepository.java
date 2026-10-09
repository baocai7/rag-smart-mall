package com.example.smartmall.knowledge.infrastructure;

import com.example.smartmall.knowledge.domain.KnowledgeIndexJobPage;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobQuery;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRepository;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobSummary;
import java.sql.Timestamp;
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
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*) " + where, Long.class,
                filters.toArray());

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
                (resultSet, rowNumber) -> new KnowledgeIndexJobSummary(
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
                        toLocalDateTime(resultSet.getTimestamp("updated_at"))),
                arguments.toArray());
        return new KnowledgeIndexJobPage(items, total == null ? 0 : total, query.page(), query.size());
    }

    private static java.time.LocalDateTime toLocalDateTime(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }
}
