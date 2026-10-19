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
        String sql = "SELECT v.id AS version_id, v.version_no, s.id AS source_id, s.title "
                + "FROM ai_knowledge_version v INNER JOIN ai_knowledge_source s ON s.id = v.source_id "
                + "WHERE v.id IN (" + placeholders + ") AND v.status = 'ACTIVE' "
                + "AND s.status = 'ENABLED' AND s.deleted_at IS NULL";
        List<SourceMetadata> rows = jdbc.query(sql, (rs, rowNum) -> new SourceMetadata(
                Long.toUnsignedString(rs.getLong("source_id")),
                Long.toUnsignedString(rs.getLong("version_id")),
                rs.getString("title"), rs.getInt("version_no")), ids.toArray());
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
}
