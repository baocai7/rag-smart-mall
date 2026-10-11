package com.example.smartmall.knowledge.infrastructure;

import com.example.smartmall.knowledge.domain.KnowledgeSourcePage;
import com.example.smartmall.knowledge.domain.KnowledgeSourceQuery;
import com.example.smartmall.knowledge.domain.KnowledgeSourceRepository;
import com.example.smartmall.knowledge.domain.KnowledgeSourceSummary;
import com.example.smartmall.knowledge.domain.KnowledgeSourceWriteRepository;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcKnowledgeSourceRepository implements KnowledgeSourceRepository, KnowledgeSourceWriteRepository {

    private static final String SELECT = """
            SELECT s.id, s.source_code, s.product_id, s.source_type, s.title,
                   s.description, s.status, s.version,
                   COUNT(v.id) AS version_count,
                   MAX(CASE WHEN v.status = 'ACTIVE' THEN v.version_no END) AS active_version_no,
                   s.updated_at
            """;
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

        String sql = SELECT + FROM + filter.where() + " " + """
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
                (resultSet, rowNumber) -> mapSource(resultSet),
                arguments.toArray());
        return new KnowledgeSourcePage(items, total == null ? 0 : total, query.page(), query.size());
    }

    @Override
    public KnowledgeSourceSummary findById(long id) {
        List<KnowledgeSourceSummary> results = jdbcTemplate.query(
                SELECT + FROM + " AND s.id = ? GROUP BY s.id",
                (resultSet, rowNumber) -> mapSource(resultSet), id);
        return results.isEmpty() ? null : results.getFirst();
    }

    @Override
    public boolean productAvailable(long productId) {
        return !jdbcTemplate.query(
                "SELECT id FROM mall_product WHERE id = ? AND deleted_at IS NULL FOR SHARE",
                (resultSet, rowNumber) -> resultSet.getLong("id"), productId).isEmpty();
    }

    @Override
    public void insert(long id, String sourceCode, Long productId, String sourceType,
            String title, String description, long createdBy) {
        jdbcTemplate.update("""
                INSERT INTO ai_knowledge_source
                    (id, source_code, product_id, source_type, title, description, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, sourceCode, productId, sourceType, title, description, createdBy);
    }

    @Override
    public boolean updateProduct(long id, Long productId, int expectedVersion) {
        return jdbcTemplate.update("""
                UPDATE ai_knowledge_source
                SET product_id = ?, version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                  AND NOT EXISTS (
                    SELECT 1 FROM ai_knowledge_version WHERE source_id = ?)
                """, productId, id, expectedVersion, id) == 1;
    }

    @Override
    public boolean hasVersion(long id) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ai_knowledge_version WHERE source_id = ?",
                Integer.class, id);
        return count != null && count > 0;
    }

    @Override
    public boolean updateMetadata(long id, String sourceType, String title, String description,
            int expectedVersion) {
        return jdbcTemplate.update("""
                UPDATE ai_knowledge_source
                SET source_type = ?, title = ?, description = ?, version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                  AND NOT EXISTS (
                    SELECT 1 FROM ai_knowledge_version WHERE source_id = ?)
                """, sourceType, title, description, id, expectedVersion, id) == 1;
    }

    @Override
    public boolean updateStatus(long id, String status, int expectedVersion) {
        return jdbcTemplate.update("""
                UPDATE ai_knowledge_source
                   SET status = ?, version = version + 1
                 WHERE id = ? AND deleted_at IS NULL AND version = ?
                """, status, id, expectedVersion) == 1;
    }

    private KnowledgeSourceSummary mapSource(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        long productId = resultSet.getLong("product_id");
        boolean productIdWasNull = resultSet.wasNull();
        Timestamp updatedAt = resultSet.getTimestamp("updated_at");
        Number activeVersionValue = (Number) resultSet.getObject("active_version_no");
        return new KnowledgeSourceSummary(
                resultSet.getLong("id"), resultSet.getString("source_code"),
                productIdWasNull ? null : productId, resultSet.getString("source_type"),
                resultSet.getString("title"), resultSet.getString("description"),
                resultSet.getString("status"), resultSet.getInt("version"),
                resultSet.getLong("version_count"),
                activeVersionValue == null ? null : activeVersionValue.intValue(),
                updatedAt == null ? null : updatedAt.toLocalDateTime());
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
