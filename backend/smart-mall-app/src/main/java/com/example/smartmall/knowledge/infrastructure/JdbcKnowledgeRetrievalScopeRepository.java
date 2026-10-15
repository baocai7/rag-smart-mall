package com.example.smartmall.knowledge.infrastructure;

import com.example.smartmall.knowledge.application.KnowledgeRetrievalScopePort;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** MySQL guard excludes drafts, disabled sources and incomplete chunk registrations. */
@Repository
public class JdbcKnowledgeRetrievalScopeRepository implements KnowledgeRetrievalScopePort {

    private final JdbcTemplate jdbcTemplate;

    public JdbcKnowledgeRetrievalScopeRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<String> findVerifiedActiveVersionIds(String sourceId, String productId, int limit) {
        if (limit < 1 || limit > 10_000) {
            throw new IllegalArgumentException("Knowledge retrieval scope limit must be between 1 and 10000.");
        }
        StringBuilder sql = new StringBuilder("""
                SELECT v.id
                  FROM ai_knowledge_version v
                  INNER JOIN ai_knowledge_source s ON s.id = v.source_id
                 WHERE v.status = 'ACTIVE'
                   AND s.status = 'ENABLED'
                   AND s.deleted_at IS NULL
                   AND v.chunk_count > 0
                   AND (SELECT COUNT(*)
                          FROM ai_knowledge_chunk c
                         WHERE c.knowledge_version_id = v.id
                           AND c.source_id = v.source_id
                           AND c.status = 'INDEXED') = v.chunk_count
                """);
        java.util.ArrayList<Object> arguments = new java.util.ArrayList<>();
        if (sourceId != null) {
            sql.append(" AND v.source_id = ?");
            arguments.add(sourceId);
        }
        if (productId != null) {
            sql.append(" AND (s.product_id IS NULL OR s.product_id = ?)");
            arguments.add(productId);
        }
        sql.append(" ORDER BY v.id LIMIT ?");
        arguments.add(limit + 1);
        List<String> versionIds = jdbcTemplate.query(sql.toString(),
                (resultSet, rowNumber) -> Long.toUnsignedString(resultSet.getLong("id")),
                arguments.toArray());
        if (versionIds.size() > limit) {
            throw new IllegalStateException("Knowledge retrieval scope exceeds the configured safety limit.");
        }
        return List.copyOf(versionIds);
    }
}
