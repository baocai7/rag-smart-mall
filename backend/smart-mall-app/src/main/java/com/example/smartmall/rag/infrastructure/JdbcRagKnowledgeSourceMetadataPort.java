package com.example.smartmall.rag.infrastructure;

import com.example.smartmall.rag.application.RagKnowledgeSourceMetadataPort;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Loads citation labels from the active MySQL knowledge records in one bounded query. */
@Repository
public class JdbcRagKnowledgeSourceMetadataPort implements RagKnowledgeSourceMetadataPort {

    private final JdbcTemplate jdbc;

    public JdbcRagKnowledgeSourceMetadataPort(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<String, SourceMetadata> findActiveByVersionIds(Collection<String> versionIds) {
        if (versionIds == null || versionIds.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = versionIds.stream().distinct().map(this::parseId).toList();
        String placeholders = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
        String sql = "SELECT v.id AS version_id, v.version_no, s.id AS source_id, s.title, s.product_id "
                + "FROM ai_knowledge_version v INNER JOIN ai_knowledge_source s ON s.id = v.source_id "
                + "WHERE v.id IN (" + placeholders + ") AND v.status = 'ACTIVE' "
                + "AND s.status = 'ENABLED' AND s.deleted_at IS NULL";
        List<SourceMetadata> rows = jdbc.query(sql, (rs, rowNum) -> new SourceMetadata(
                Long.toUnsignedString(rs.getLong("source_id")),
                Long.toUnsignedString(rs.getLong("version_id")),
                rs.getString("title"), rs.getInt("version_no"), rs.getObject("product_id")==null?null:rs.getString("product_id")), ids.toArray());
        Map<String, SourceMetadata> result = new LinkedHashMap<>();
        rows.forEach(row -> result.put(row.versionId(), row));
        return Map.copyOf(result);
    }

    private long parseId(String value) {
        try {
            long id = Long.parseUnsignedLong(value == null ? "" : value);
            if (id == 0) {
                throw new IllegalArgumentException("Knowledge version ID must be positive.");
            }
            return id;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Knowledge version ID must be an unsigned decimal ID.", exception);
        }
    }

    @Override
    public Map<String, ChunkMetadata> findActiveChunksByDocumentIds(Collection<String> documentIds) {
        if (documentIds == null || documentIds.isEmpty()) return Map.of();
        if (documentIds.size() > 100 || documentIds.stream()
                .anyMatch(id -> id == null || id.isBlank() || id.length() > 128)) {
            throw new IllegalArgumentException("Knowledge document IDs exceed the bounded lookup.");
        }
        List<String> ids = documentIds.stream().distinct().toList();
        String placeholders = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
        String sql = """
                SELECT c.id, c.es_doc_id, c.source_id, c.knowledge_version_id,
                       LOWER(HEX(c.content_hash)) AS content_hash, c.page_from, c.page_to
                FROM ai_knowledge_chunk c
                JOIN ai_knowledge_version v ON v.id=c.knowledge_version_id AND v.source_id=c.source_id
                JOIN ai_knowledge_source s ON s.id=c.source_id
                WHERE c.status='INDEXED' AND v.status='ACTIVE' AND s.status='ENABLED' AND s.deleted_at IS NULL
                  AND c.es_doc_id IN (
                """ + placeholders + ")";
        List<ChunkMetadata> rows = jdbc.query(sql, (rs, row) -> new ChunkMetadata(rs.getLong("id"),
                rs.getString("es_doc_id"), Long.toUnsignedString(rs.getLong("source_id")),
                Long.toUnsignedString(rs.getLong("knowledge_version_id")), rs.getString("content_hash"),
                rs.getObject("page_from", Integer.class), rs.getObject("page_to", Integer.class)), ids.toArray());
        Map<String, ChunkMetadata> result = new LinkedHashMap<>();
        rows.forEach(row -> result.put(row.documentId(), row));
        return Map.copyOf(result);
    }
}
