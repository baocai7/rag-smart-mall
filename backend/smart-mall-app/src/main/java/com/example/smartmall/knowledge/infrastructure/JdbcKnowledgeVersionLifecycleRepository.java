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
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcKnowledgeVersionLifecycleRepository implements KnowledgeVersionLifecycleRepository {
    private final JdbcTemplate jdbc;

    public JdbcKnowledgeVersionLifecycleRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public String currentPublisherRole(long actorId) {
        return jdbc.query("""
                SELECT r.role_code FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id = u.id
                  JOIN sys_role r ON r.id = ur.role_id AND r.status = 'ACTIVE'
                 WHERE u.id = ? AND u.status = 'ACTIVE' AND u.deleted_at IS NULL
                   AND r.role_code IN ('PLATFORM_ADMIN', 'PRODUCT_OPERATOR')
                   AND EXISTS (SELECT 1 FROM sys_user_role granted
                     JOIN sys_role gr ON gr.id = granted.role_id AND gr.status = 'ACTIVE'
                     JOIN sys_role_permission rp ON rp.role_id = gr.id
                     JOIN sys_permission p ON p.id = rp.permission_id
                     WHERE granted.user_id = u.id AND p.permission_code = 'knowledge:manage')
                 ORDER BY CASE r.role_code WHEN 'PLATFORM_ADMIN' THEN 0 ELSE 1 END LIMIT 1
                """, rs -> rs.next() ? rs.getString(1) : null, actorId);
    }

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
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public KnowledgeVersionActionResult activate(KnowledgeVersionPublication verified, int expectedSourceVersion,
            long actorId, String traceId, boolean rollback, LocalDateTime now, KnowledgeVersionActionConsent consent) {
        requireConsent(consent,verified.versionId(),expectedSourceVersion,rollback?KnowledgeVersionActionConsent.Operation.ROLLBACK:KnowledgeVersionActionConsent.Operation.PUBLISH);
        requirePublisher(actorId);
        var current = requireFound(verified.versionId(), actorId);
        lockSource(verified.sourceId(), expectedSourceVersion, true, actorId);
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
        audit(current.versionId(), actorId, requirePublisher(actorId), traceId,
                rollback ? "KNOWLEDGE_VERSION_ROLLBACK" : "KNOWLEDGE_VERSION_PUBLISHED",
                current.status(), "ACTIVE", expectedSourceVersion, previous, now, consent);
        return new KnowledgeVersionActionResult(current.versionId(), current.sourceId(), "ACTIVE",
                expectedSourceVersion + 1, previous);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public KnowledgeVersionActionResult disable(long versionId, int expectedSourceVersion,
            long actorId, String traceId, LocalDateTime now, KnowledgeVersionActionConsent consent) {
        requireConsent(consent,versionId,expectedSourceVersion,KnowledgeVersionActionConsent.Operation.DISABLE);
        requirePublisher(actorId);
        var initial = requireFound(versionId, actorId);
        lockSource(initial.sourceId(), expectedSourceVersion, false, actorId);
        var current = requireFound(versionId, actorId);
        if (!"ACTIVE".equals(current.status())) throw conflict();
        if (jdbc.update("UPDATE ai_knowledge_version SET status = 'DISABLED', disabled_at = ?, updated_at = ? WHERE id = ? AND status = 'ACTIVE'",
                now, now, versionId) != 1) throw conflict();
        bumpSource(current.sourceId(), expectedSourceVersion);
        audit(versionId, actorId, requirePublisher(actorId), traceId, "KNOWLEDGE_VERSION_DISABLED", "ACTIVE", "DISABLED",
                expectedSourceVersion, null, now, consent);
        return new KnowledgeVersionActionResult(versionId, current.sourceId(), "DISABLED", expectedSourceVersion + 1, null);
    }

    private void requireConsent(KnowledgeVersionActionConsent consent,long id,int sourceVersion,KnowledgeVersionActionConsent.Operation operation){
        if(consent==null)throw new ApiException(ErrorCode.VALIDATION_FAILED,"Explicit knowledge action confirmation is required.");
        consent.requireMatches(id,sourceVersion,operation);
    }
    private String requirePublisher(long actorId) {
        String role = currentPublisherRole(actorId);
        if (role == null) {
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Current knowledge publication permission is required.");
        }
        return role;
    }

    private KnowledgeVersionPublication requireFound(long versionId, long actorId) {
        var found = findPublication(versionId);
        if (found.isEmpty()) {
            requirePublisher(actorId);
            throw notFound();
        }
        return found.get();
    }

    private void lockSource(long sourceId, int expectedVersion, boolean requireEnabled, long actorId) {
        if (expectedVersion < 0 || expectedVersion == Integer.MAX_VALUE) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Source version is outside the supported update range.");
        }
        var sources = jdbc.query("SELECT version, status FROM ai_knowledge_source WHERE id = ? AND deleted_at IS NULL FOR UPDATE",
                (rs, row) -> new SourceState(rs.getInt(1), rs.getString(2)), sourceId);
        if (sources.isEmpty()) {
            requirePublisher(actorId);
            throw notFound();
        }
        var source = sources.getFirst();
        if (source.version() != expectedVersion || (requireEnabled && !"ENABLED".equals(source.status()))) throw conflict();
    }

    private void bumpSource(long sourceId, int expectedVersion) {
        if (jdbc.update("UPDATE ai_knowledge_source SET version = version + 1 WHERE id = ? AND version = ?",
                sourceId, expectedVersion) != 1) throw conflict();
    }

    private void audit(long versionId, long actorId, String role, String traceId, String action,
            String before, String after, int sourceVersion, Long previous, LocalDateTime now, KnowledgeVersionActionConsent consent) {
        jdbc.update("""
                INSERT INTO sys_audit_log
                    (id, trace_id, actor_user_id, actor_role_code, action_code, target_type, target_id,
                     result_code, before_json, after_json, created_at)
                VALUES (?, ?, ?, ?, ?, 'AI_KNOWLEDGE_VERSION', ?, 'SUCCESS',
                    JSON_OBJECT('status', ?, 'sourceVersion', ?),
                    JSON_OBJECT('status', ?, 'sourceVersion', ?, 'replacedVersionId', ?, 'confirmedAction', ?, 'confirmationSha256', ?, 'reason', ?, 'reasonSha256', ?), ?)
                """, IdWorker.getId(), traceId, actorId, role, action, Long.toUnsignedString(versionId),
                before, sourceVersion, after, sourceVersion + 1,
                previous == null ? null : Long.toUnsignedString(previous), consent.operation().name(),consent.confirmationSha256(),consent.reason(),consent.reasonSha256(),now);
    }

    private ApiException notFound() { return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge version was not found."); }
    private ApiException conflict() { return new ApiException(ErrorCode.STATE_CONFLICT, "Knowledge version or source changed, or is not eligible for this operation."); }
    private record SourceState(int version, String status) { }
}
