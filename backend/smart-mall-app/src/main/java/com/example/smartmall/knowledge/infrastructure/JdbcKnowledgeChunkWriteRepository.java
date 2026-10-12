package com.example.smartmall.knowledge.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.knowledge.domain.KnowledgeChunkWriteRepository;
import com.example.smartmall.knowledge.domain.KnowledgeIndexedChunk;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Idempotent provenance registration after the ES read-back gate. */
@Repository
public class JdbcKnowledgeChunkWriteRepository implements KnowledgeChunkWriteRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcKnowledgeChunkWriteRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional
    public void registerIndexed(long sourceId, long versionId, List<KnowledgeIndexedChunk> chunks,
            LocalDateTime indexedAt) {
        if (sourceId <= 0 || versionId <= 0 || chunks == null || chunks.isEmpty()
                || indexedAt == null) {
            throw new IllegalArgumentException("Verified chunk registration input is invalid.");
        }
        Set<Integer> chunkNumbers = chunks.stream().map(KnowledgeIndexedChunk::chunkNo)
                .collect(Collectors.toSet());
        if (chunkNumbers.size() != chunks.size()
                || chunkNumbers.stream().anyMatch(number -> number < 1 || number > chunks.size())) {
            throw new IllegalArgumentException("Verified chunks must be unique and contiguous.");
        }
        Map<Integer, ExistingChunk> existing = new HashMap<>();
        jdbcTemplate.query("""
                SELECT source_id, chunk_no, page_from, page_to, token_count, content_hash, es_doc_id
                  FROM ai_knowledge_chunk
                 WHERE knowledge_version_id = ?
                """, (RowCallbackHandler) rs -> existing.put(rs.getInt("chunk_no"), new ExistingChunk(
                rs.getLong("source_id"), rs.getInt("chunk_no"), nullableInt(rs.getObject("page_from")),
                nullableInt(rs.getObject("page_to")), rs.getInt("token_count"),
                HexFormat.of().formatHex(rs.getBytes("content_hash")), rs.getString("es_doc_id"))),
                versionId);
        if (existing.size() > chunks.size()) {
            throw new IllegalStateException("Existing chunk rows exceed the verified ES snapshot.");
        }
        for (KnowledgeIndexedChunk chunk : chunks) {
            ExistingChunk row = existing.get(chunk.chunkNo());
            if (row != null && !row.matches(sourceId, chunk)) {
                throw new IllegalStateException("Existing chunk provenance does not match verified ES data.");
            }
        }
        for (KnowledgeIndexedChunk chunk : chunks) {
            if (existing.containsKey(chunk.chunkNo())) {
                continue;
            }
            jdbcTemplate.update("""
                    INSERT INTO ai_knowledge_chunk
                        (id, source_id, knowledge_version_id, chunk_no, es_doc_id,
                         page_from, page_to, token_count, content_hash, status, indexed_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'INDEXED', ?)
                    """, IdWorker.getId(), sourceId, versionId, chunk.chunkNo(), chunk.esDocumentId(),
                    chunk.pageFrom(), chunk.pageTo(), chunk.tokenCount(),
                    HexFormat.of().parseHex(chunk.contentHash()), Timestamp.valueOf(indexedAt));
        }
        if (jdbcTemplate.update("""
                UPDATE ai_knowledge_version
                   SET chunk_count = ?, updated_at = ?
                 WHERE id = ? AND source_id = ?
                """, chunks.size(), Timestamp.valueOf(indexedAt), versionId, sourceId) != 1) {
            throw new IllegalStateException("Knowledge version disappeared during chunk registration.");
        }
    }

    private static Integer nullableInt(Object value) {
        return value == null ? null : ((Number) value).intValue();
    }

    private record ExistingChunk(long sourceId, int chunkNo, Integer pageFrom, Integer pageTo, int tokenCount,
            String contentHash, String esDocumentId) {
        boolean matches(long expectedSourceId, KnowledgeIndexedChunk expected) {
            return sourceId == expectedSourceId && chunkNo == expected.chunkNo()
                    && java.util.Objects.equals(pageFrom, expected.pageFrom())
                    && java.util.Objects.equals(pageTo, expected.pageTo())
                    && tokenCount == expected.tokenCount() && contentHash.equalsIgnoreCase(expected.contentHash())
                    && esDocumentId.equals(expected.esDocumentId());
        }
    }
}
