package com.example.smartmall.knowledge.infrastructure;

import com.example.smartmall.knowledge.domain.KnowledgeSourcePage;
import com.example.smartmall.knowledge.domain.KnowledgeSourceQuery;
import com.example.smartmall.knowledge.domain.KnowledgeSourceRepository;
import com.example.smartmall.knowledge.domain.KnowledgeSourceSummary;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcKnowledgeSourceRepository implements KnowledgeSourceRepository {

    private static final String FROM = """
            FROM ai_knowledge_source s
            LEFT JOIN ai_knowledge_version v ON v.source_id = s.id
            WHERE s.deleted_at IS NULL
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcKnowledgeSourceRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public KnowledgeSourcePage findPage(KnowledgeSourceQuery query) {
        Filter filter = filter(query);
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ai_knowledge_source s WHERE s.deleted_at IS NULL"
                        + filter.where(),
                Long.class,
                filter.arguments().toArray());

        String sql = """
                SELECT s.id,
                       s.source_code,
                       s.product_id,
                       s.source_type,
                       s.title,
                       s.description,
                       s.status,
                       s.version,
                       COUNT(v.id) AS version_count,
                       MAX(CASE WHEN v.status = 'ACTIVE' THEN v.version_no END) AS active_version_no,
                       s.updated_at
                """ + FROM + filter.where() + " " + """
                GROUP BY s.id, s.source_code, s.product_id, s.source_type, s.title,
                         s.description, s.status, s.version, s.updated_at
                ORDER BY s.updated_at DESC, s.id DESC
                LIMIT ? OFFSET ?
                """;
        List<Object> arguments = new ArrayList<>(filter.arguments());
        arguments.add(query.size());
        arguments.add((long) (query.page() - 1) * query.size());
        List<KnowledgeSourceSummary> items = jdbcTemplate.query(
                sql,
                (resultSet, rowNumber) -> {
                    long productId = resultSet.getLong("product_id");
                    boolean productIdWasNull = resultSet.wasNull();
                    Timestamp updatedAt = resultSet.getTimestamp("updated_at");
                    Number activeVersionValue = (Number) resultSet.getObject("active_version_no");
                    return new KnowledgeSourceSummary(
                            resultSet.getLong("id"),
                            resultSet.getString("source_code"),
                            productIdWasNull ? null : productId,
                            resultSet.getString("source_type"),
                            resultSet.getString("title"),
                            resultSet.getString("description"),
                            resultSet.getString("status"),
                            resultSet.getInt("version"),
                            resultSet.getLong("version_count"),
                            activeVersionValue == null ? null : activeVersionValue.intValue(),
                            updatedAt == null ? null : updatedAt.toLocalDateTime());
                },
                arguments.toArray());
        return new KnowledgeSourcePage(items, total == null ? 0 : total, query.page(), query.size());
    }

    private Filter filter(KnowledgeSourceQuery query) {
        StringBuilder where = new StringBuilder();
        List<Object> arguments = new ArrayList<>();
        if (query.productId() != null) {
            where.append(" AND s.product_id = ?");
            arguments.add(query.productId());
        }
        if (query.status() != null) {
            where.append(" AND s.status = ?");
            arguments.add(query.status());
        }
        return new Filter(where.toString(), arguments);
    }

    private record Filter(String where, List<Object> arguments) {
    }
}
