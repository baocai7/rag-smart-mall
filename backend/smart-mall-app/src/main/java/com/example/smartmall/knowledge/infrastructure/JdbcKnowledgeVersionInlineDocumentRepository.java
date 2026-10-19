package com.example.smartmall.knowledge.infrastructure;

import com.example.smartmall.knowledge.domain.KnowledgeVersionInlineDocument;
import com.example.smartmall.knowledge.domain.KnowledgeVersionInlineDocumentRepository;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcKnowledgeVersionInlineDocumentRepository
        implements KnowledgeVersionInlineDocumentRepository {

    private final JdbcTemplate jdbc;

    public JdbcKnowledgeVersionInlineDocumentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<KnowledgeVersionInlineDocument> findInlineDocument(long versionId) {
        return jdbc.query("""
                SELECT v.id, s.title, v.inline_content, v.content_hash
                FROM ai_knowledge_version v
                JOIN ai_knowledge_source s ON s.id = v.source_id
                WHERE v.id = ? AND v.file_id IS NULL AND v.inline_content IS NOT NULL
                  AND s.deleted_at IS NULL
                """, (rs, row) -> new KnowledgeVersionInlineDocument(
                rs.getLong("id"), rs.getString("title"),
                rs.getString("inline_content"), rs.getBytes("content_hash")), versionId)
                .stream().findFirst();
    }
}
