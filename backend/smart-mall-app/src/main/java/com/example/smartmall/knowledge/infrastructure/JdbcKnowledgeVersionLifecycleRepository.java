package com.example.smartmall.knowledge.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.knowledge.domain.*;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcKnowledgeVersionLifecycleRepository implements KnowledgeVersionLifecycleRepository {
    private final JdbcTemplate jdbc;

    public JdbcKnowledgeVersionLifecycleRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public Optional<KnowledgeVersionPublication> findPublication(long versionId) {
        var versions = jdbc.query("""
                SELECT v.id, v.source_id, s.version, v.status, s.status AS source_status, v.chunk_count,
                       (SELECT j.target_version FROM ops_index_job j
                         WHERE j.knowledge_version_id = v.id AND j.job_type = 'KNOWLEDGE_INDEX'
                           AND j.status = 'SUCCEEDED' AND j.stage = 'DONE'
                         ORDER BY j.finished_at DESC, j.id DESC LIMIT 1) AS index_version
                FROM ai_knowledge_version v JOIN ai_knowledge_source s ON s.id = v.source_id
                WHERE v.id = ? AND s.deleted_at IS NULL
                """, (rs, row) -> new KnowledgeVersionPublication(rs.getLong("id"), rs.getLong("source_id"),
                        rs.getInt("version"), rs.getString("status"), rs.getString("source_status"),
                        rs.getInt("index_version"), rs.getInt("chunk_count"), java.util.List.of()), versionId);
        if (versions.isEmpty()) return Optional.empty();
        var version = versions.getFirst();
        var chunks = jdbc.query("""
                SELECT chunk_no, page_from, page_to, token_count, content_hash, es_doc_id
                FROM ai_knowledge_chunk WHERE knowledge_version_id = ? AND source_id = ? AND status = 'INDEXED'
                ORDER BY chunk_no
                """, (rs, row) -> new KnowledgeIndexedChunk(rs.getInt("chunk_no"),
                        rs.getObject("page_from", Integer.class), rs.getObject("page_to", Integer.class),
                        rs.getInt("token_count"), HexFormat.of().formatHex(rs.getBytes("content_hash")),
                        rs.getString("es_doc_id")), versionId, version.sourceId());
        return Optional.of(new KnowledgeVersionPublication(version.versionId(), version.sourceId(),
                version.sourceVersion(), version.status(), version.sourceStatus(), version.indexVersion(),
                version.chunkCount(), chunks));
    }

    @Override
    @Transactional
    public KnowledgeVersionActionResult activate(KnowledgeVersionPublication verified, int expectedSourceVersion,
            long actorId, String actorRole, String traceId, boolean rollback, LocalDateTime now) {
        lockSource(verified.sourceId(), expectedSourceVersion, true);
        var current = findPublication(verified.versionId()).orElseThrow(this::notFound);
        if (!verified.equals(current) || !(rollback ? "DISABLED" : "INDEXING").equals(current.status())) {
            throw conflict();
        }
        var active = jdbc.query("SELECT id FROM ai_knowledge_version WHERE source_id = ? AND status = 'ACTIVE' FOR UPDATE",
                (rs, row) -> rs.getLong(1), current.sourceId());
        Long previous = active.isEmpty() ? null : active.getFirst();
        if (previous != null) {
            jdbc.update("UPDATE ai_knowledge_version SET status = 'DISABLED', disabled_at = ?, updated_at = ? WHERE id = ?",
                    now, now, previous);
        }
        if (jdbc.update("""
                UPDATE ai_knowledge_version SET status = 'ACTIVE', published_by = ?, published_at = ?,
                    disabled_at = NULL, updated_at = ? WHERE id = ? AND status = ?
                """, actorId, now, now, current.versionId(), current.status()) != 1) throw conflict();
        bumpSource(current.sourceId(), expectedSourceVersion);
        audit(current.versionId(), actorId, actorRole, traceId,
                rollback ? "KNOWLEDGE_VERSION_ROLLBACK" : "KNOWLEDGE_VERSION_PUBLISHED",
                current.status(), "ACTIVE", expectedSourceVersion, previous, now);
        return new KnowledgeVersionActionResult(current.versionId(), current.sourceId(), "ACTIVE",
                expectedSourceVersion + 1, previous);
    }

    @Override
    @Transactional
    public KnowledgeVersionActionResult disable(long versionId, int expectedSourceVersion,
            long actorId, String actorRole, String traceId, LocalDateTime now) {
        var initial = findPublication(versionId).orElseThrow(this::notFound);
        lockSource(initial.sourceId(), expectedSourceVersion, false);
        var current = findPublication(versionId).orElseThrow(this::notFound);
        if (!"ACTIVE".equals(current.status())) throw conflict();
        if (jdbc.update("UPDATE ai_knowledge_version SET status = 'DISABLED', disabled_at = ?, updated_at = ? WHERE id = ? AND status = 'ACTIVE'",
                now, now, versionId) != 1) throw conflict();
        bumpSource(current.sourceId(), expectedSourceVersion);
        audit(versionId, actorId, actorRole, traceId, "KNOWLEDGE_VERSION_DISABLED", "ACTIVE", "DISABLED",
                expectedSourceVersion, null, now);
        return new KnowledgeVersionActionResult(versionId, current.sourceId(), "DISABLED", expectedSourceVersion + 1, null);
    }

    private void lockSource(long sourceId, int expectedVersion, boolean requireEnabled) {
        var sources = jdbc.query("SELECT version, status FROM ai_knowledge_source WHERE id = ? AND deleted_at IS NULL FOR UPDATE",
                (rs, row) -> new SourceState(rs.getInt(1), rs.getString(2)), sourceId);
        if (sources.isEmpty()) throw notFound();
        var source = sources.getFirst();
        if (source.version() != expectedVersion || (requireEnabled && !"ENABLED".equals(source.status()))) throw conflict();
    }

    private void bumpSource(long sourceId, int expectedVersion) {
        if (jdbc.update("UPDATE ai_knowledge_source SET version = version + 1 WHERE id = ? AND version = ?",
                sourceId, expectedVersion) != 1) throw conflict();
    }

    private void audit(long versionId, long actorId, String role, String traceId, String action,
            String before, String after, int sourceVersion, Long previous, LocalDateTime now) {
        jdbc.update("""
                INSERT INTO sys_audit_log
                    (id, trace_id, actor_user_id, actor_role_code, action_code, target_type, target_id,
                     result_code, before_json, after_json, created_at)
                VALUES (?, ?, ?, ?, ?, 'AI_KNOWLEDGE_VERSION', ?, 'SUCCESS',
                    JSON_OBJECT('status', ?, 'sourceVersion', ?),
                    JSON_OBJECT('status', ?, 'sourceVersion', ?, 'replacedVersionId', ?), ?)
                """, IdWorker.getId(), traceId, actorId, role, action, Long.toUnsignedString(versionId),
                before, sourceVersion, after, sourceVersion + 1,
                previous == null ? null : Long.toUnsignedString(previous), now);
    }

    private ApiException notFound() { return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge version was not found."); }
    private ApiException conflict() { return new ApiException(ErrorCode.STATE_CONFLICT, "Knowledge version or source changed, or is not eligible for this operation."); }
    private record SourceState(int version, String status) { }
}
