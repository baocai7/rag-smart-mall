package com.example.smartmall.knowledge.infrastructure;

import com.example.smartmall.knowledge.domain.KnowledgeVersionIndexContext;
import com.example.smartmall.knowledge.domain.KnowledgeVersionIndexContextRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcKnowledgeVersionIndexContextRepository
        implements KnowledgeVersionIndexContextRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcKnowledgeVersionIndexContextRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<KnowledgeVersionIndexContext> findByVersionId(long versionId) {
        List<KnowledgeVersionIndexContext> result = jdbcTemplate.query("""
                SELECT v.id, v.source_id, s.product_id
                  FROM ai_knowledge_version v
                  INNER JOIN ai_knowledge_source s ON s.id = v.source_id
                 WHERE v.id = ? AND s.deleted_at IS NULL
        """, (rs, rowNum) -> {
            long productId = rs.getLong("product_id");
            boolean productIdWasNull = rs.wasNull();
            return new KnowledgeVersionIndexContext(rs.getLong("id"), rs.getLong("source_id"),
                    productIdWasNull ? null : productId);
        }, versionId);
        return result.stream().findFirst();
    }
}
