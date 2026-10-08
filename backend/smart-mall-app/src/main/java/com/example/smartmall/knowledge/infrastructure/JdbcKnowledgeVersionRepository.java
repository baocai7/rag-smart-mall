package com.example.smartmall.knowledge.infrastructure;

import com.example.smartmall.knowledge.domain.KnowledgeVersionPage;
import com.example.smartmall.knowledge.domain.KnowledgeVersionQuery;
import com.example.smartmall.knowledge.domain.KnowledgeVersionRepository;
import com.example.smartmall.knowledge.domain.KnowledgeVersionSummary;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcKnowledgeVersionRepository implements KnowledgeVersionRepository {

    private static final String SOURCE_GUARD = """
            FROM ai_knowledge_version v
            INNER JOIN ai_knowledge_source s ON s.id = v.source_id
            WHERE v.source_id = ? AND s.deleted_at IS NULL
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcKnowledgeVersionRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public KnowledgeVersionPage findPage(KnowledgeVersionQuery query) {
        List<Object> filterArguments = new ArrayList<>();
        filterArguments.add(query.sourceId());
        String statusClause = "";
        if (query.status() != null) {
            statusClause = " AND v.status = ?";
            filterArguments.add(query.status());
        }
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) " + SOURCE_GUARD + statusClause,
                Long.class,
                filterArguments.toArray());

        String sql = """
                SELECT v.id, v.source_id, v.version_no, v.content_hash, v.status,
                       v.parser_version, v.page_count, v.char_count, v.chunk_count,
                       v.error_code, v.error_message, v.published_at, v.created_at,
                       v.updated_at
                """ + SOURCE_GUARD + statusClause + " " + """
                ORDER BY v.version_no DESC, v.id DESC
                LIMIT ? OFFSET ?
                """;
        List<Object> arguments = new ArrayList<>(filterArguments);
        arguments.add(query.size());
        arguments.add((long) (query.page() - 1) * query.size());
        List<KnowledgeVersionSummary> items = jdbcTemplate.query(
                sql,
                (resultSet, rowNumber) -> new KnowledgeVersionSummary(
                        resultSet.getLong("id"),
                        resultSet.getLong("source_id"),
                        resultSet.getInt("version_no"),
                        HexFormat.of().formatHex(resultSet.getBytes("content_hash")),
                        resultSet.getString("status"),
                        resultSet.getString("parser_version"),
                        resultSet.getInt("page_count"),
                        resultSet.getInt("char_count"),
                        resultSet.getInt("chunk_count"),
                        resultSet.getString("error_code"),
                        resultSet.getString("error_message"),
                        toLocalDateTime(resultSet.getTimestamp("published_at")),
                        toLocalDateTime(resultSet.getTimestamp("created_at")),
                        toLocalDateTime(resultSet.getTimestamp("updated_at"))),
                arguments.toArray());
        return new KnowledgeVersionPage(items, total == null ? 0 : total, query.page(), query.size());
    }

    private static java.time.LocalDateTime toLocalDateTime(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }
}
