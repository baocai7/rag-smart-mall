package com.example.smartmall.faq.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.faq.domain.*;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcFaqRepository implements FaqRepository {

    private static final String SUMMARY_SELECT = """
            SELECT f.id, f.faq_code, f.product_id, f.title, f.status, f.version,
                   av.version_no AS active_version_no,
                   lv.version_no AS latest_version_no, lv.status AS latest_version_status,
                   f.updated_at
            FROM ai_faq f
            LEFT JOIN ai_faq_version av ON av.faq_id = f.id AND av.status = 'ACTIVE'
            LEFT JOIN ai_faq_version lv ON lv.id = (
                SELECT x.id FROM ai_faq_version x WHERE x.faq_id = f.id
                ORDER BY x.version_no DESC, x.id DESC LIMIT 1)
            WHERE f.deleted_at IS NULL
            """;

    private final JdbcTemplate jdbc;

    public JdbcFaqRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean mayManage(long actorId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='faq:manage'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    @Override
    public FaqPage findPage(Long productId, String status, int page, int size) {
        StringBuilder filter = new StringBuilder();
        List<Object> args = new ArrayList<>();
        if (productId != null) {
            filter.append(" AND f.product_id = ?");
            args.add(productId);
        }
        if (status != null) {
            filter.append(" AND f.status = ?");
            args.add(status);
        }
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_faq f WHERE f.deleted_at IS NULL" + filter,
                Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add((long) (page - 1) * size);
        List<FaqSummary> items = jdbc.query(SUMMARY_SELECT + filter +
                        " ORDER BY f.updated_at DESC, f.id DESC LIMIT ? OFFSET ?",
                (rs, row) -> mapSummary(rs), pageArgs.toArray());
        return new FaqPage(items, total == null ? 0 : total, page, size);
    }

    @Override
    public FaqDetail findDetail(long faqId) {
        List<FaqSummary> faqs = jdbc.query(SUMMARY_SELECT + " AND f.id = ?",
                (rs, row) -> mapSummary(rs), faqId);
        if (faqs.isEmpty()) {
            throw notFound();
        }
        List<FaqVersionSummary> versions = jdbc.query("""
                SELECT v.id, v.version_no, v.question, v.answer, v.status,
                       v.knowledge_version_id, k.status AS knowledge_status,
                       j.id AS job_id, j.job_no, j.status AS job_status,
                       v.effective_from, v.effective_to, v.created_by,
                       v.approved_by, v.approved_at, v.created_at
                FROM ai_faq_version v
                LEFT JOIN ai_knowledge_version k ON k.id = v.knowledge_version_id
                LEFT JOIN ops_index_job j ON j.id = (
                    SELECT x.id FROM ops_index_job x
                    WHERE x.knowledge_version_id = v.knowledge_version_id
                      AND x.job_type = 'KNOWLEDGE_INDEX'
                    ORDER BY x.created_at DESC, x.id DESC LIMIT 1)
                WHERE v.faq_id = ?
                ORDER BY v.version_no DESC, v.id DESC
                """, (rs, row) -> new FaqVersionSummary(
                rs.getLong("id"), rs.getInt("version_no"),
                rs.getString("question"), rs.getString("answer"), rs.getString("status"),
                nullableLong(rs, "knowledge_version_id"), rs.getString("knowledge_status"),
                nullableLong(rs, "job_id"), rs.getString("job_no"), rs.getString("job_status"),
                time(rs.getTimestamp("effective_from")), time(rs.getTimestamp("effective_to")),
                rs.getLong("created_by"), nullableLong(rs, "approved_by"),
                time(rs.getTimestamp("approved_at")), time(rs.getTimestamp("created_at"))), faqId);
        return new FaqDetail(faqs.getFirst(), versions);
    }

    @Override
    public boolean productExists(long productId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM mall_product WHERE id = ? AND deleted_at IS NULL",
                Integer.class, productId);
        return count != null && count == 1;
    }

    @Override
    @Transactional
    public FaqDetail create(long faqId, String faqCode, Long productId, String title,
            long versionId, String question, String answer, LocalDateTime effectiveFrom,
            LocalDateTime effectiveTo, long actorId, String actorRole,
            String traceId, LocalDateTime now) {
        jdbc.update("""
                INSERT INTO ai_faq
                    (id, faq_code, product_id, title, status, created_by)
                VALUES (?, ?, ?, ?, 'ENABLED', ?)
                """, faqId, faqCode, productId, title, actorId);
        jdbc.update("""
                INSERT INTO ai_faq_version
                    (id, faq_id, version_no, question, answer, status,
                     effective_from, effective_to, created_by)
                VALUES (?, ?, 1, ?, ?, 'DRAFT', ?, ?, ?)
                """, versionId, faqId, question, answer, effectiveFrom, effectiveTo, actorId);
        audit(faqId, actorId, actorRole, traceId, "FAQ_CREATED", null,
                "DRAFT", 0, now);
        return findDetail(faqId);
    }

    @Override
    @Transactional
    public FaqDetail createDraftVersion(long faqId, int expectedFaqVersion, long versionId,
            String question, String answer, LocalDateTime effectiveFrom,
            LocalDateTime effectiveTo, long actorId, String actorRole,
            String traceId, LocalDateTime now) {
        FaqState faq = lockFaq(faqId, expectedFaqVersion, true);
        Integer next = jdbc.queryForObject(
                "SELECT COALESCE(MAX(version_no), 0) + 1 FROM ai_faq_version WHERE faq_id = ?",
                Integer.class, faqId);
        jdbc.update("""
                INSERT INTO ai_faq_version
                    (id, faq_id, version_no, question, answer, status,
                     effective_from, effective_to, created_by)
                VALUES (?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?)
                """, versionId, faqId, next, question, answer, effectiveFrom, effectiveTo, actorId);
        bumpFaq(faqId, expectedFaqVersion);
        audit(faqId, actorId, actorRole, traceId, "FAQ_DRAFT_VERSION_CREATED",
                faq.status(), "DRAFT", expectedFaqVersion, now);
        return findDetail(faqId);
    }

    @Override
    @Transactional
    public FaqDetail updateDraft(long faqId, long versionId, int expectedFaqVersion,
            String question, String answer, LocalDateTime effectiveFrom,
            LocalDateTime effectiveTo, long actorId, String actorRole,
            String traceId, LocalDateTime now) {
        lockFaq(faqId, expectedFaqVersion, true);
        if (jdbc.update("""
                UPDATE ai_faq_version
                SET question = ?, answer = ?, effective_from = ?, effective_to = ?
                WHERE id = ? AND faq_id = ? AND status = 'DRAFT'
                  AND approved_by IS NULL AND knowledge_version_id IS NULL
                """, question, answer, effectiveFrom, effectiveTo, versionId, faqId) != 1) {
            throw conflict();
        }
        bumpFaq(faqId, expectedFaqVersion);
        audit(faqId, actorId, actorRole, traceId, "FAQ_DRAFT_UPDATED",
                "DRAFT", "DRAFT", expectedFaqVersion, now);
        return findDetail(faqId);
    }

    @Override
    @Transactional
    public FaqDetail submit(long faqId, long versionId, int expectedFaqVersion,
            long actorId, String actorRole, String traceId, LocalDateTime now) {
        lockFaq(faqId, expectedFaqVersion, true);
        if (jdbc.update("""
                UPDATE ai_faq_version SET status = 'PENDING_REVIEW'
                WHERE id = ? AND faq_id = ? AND status = 'DRAFT'
                  AND approved_by IS NULL AND knowledge_version_id IS NULL
                """, versionId, faqId) != 1) {
            throw conflict();
        }
        bumpFaq(faqId, expectedFaqVersion);
        audit(faqId, actorId, actorRole, traceId, "FAQ_SUBMITTED",
                "DRAFT", "PENDING_REVIEW", expectedFaqVersion, now);
        return findDetail(faqId);
    }

    @Override
    @Transactional
    public FaqApprovalResult approveAndEnqueue(long faqId, long faqVersionId,
            int expectedFaqVersion, long knowledgeSourceId, long knowledgeVersionId,
            long indexJobId, String indexJobNo, byte[] idempotencyKey,
            String inlineContent, byte[] contentHash, long actorId, String actorRole,
            String traceId, LocalDateTime now) {
        FaqState faq = lockFaq(faqId, expectedFaqVersion, true);
        FaqVersionState version = lockVersion(faqId, faqVersionId);
        if (!"PENDING_REVIEW".equals(version.status()) || version.approvedBy() != null
                || version.knowledgeVersionId() != null || version.createdBy() == actorId) {
            throw conflict();
        }
        String sourceCode = "FAQ-" + faq.faqCode();
        List<Long> sourceIds = jdbc.query("""
                SELECT id FROM ai_knowledge_source
                WHERE source_code = ? AND source_type = 'FAQ' AND deleted_at IS NULL
                FOR UPDATE
                """, (rs, row) -> rs.getLong(1), sourceCode);
        long sourceId;
        if (sourceIds.isEmpty()) {
            jdbc.update("""
                    INSERT INTO ai_knowledge_source
                        (id, source_code, product_id, source_type, title, description,
                         status, created_by)
                    VALUES (?, ?, ?, 'FAQ', ?, 'Reviewed FAQ knowledge', 'ENABLED', ?)
                    """, knowledgeSourceId, sourceCode, faq.productId(), faq.title(), actorId);
            sourceId = knowledgeSourceId;
        } else {
            sourceId = sourceIds.getFirst();
            Integer enabled = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM ai_knowledge_source
                    WHERE id = ? AND status = 'ENABLED' AND product_id <=> ?
                    """, Integer.class, sourceId, faq.productId());
            if (enabled == null || enabled != 1) {
                throw conflict();
            }
        }
        Integer versionNo = jdbc.queryForObject(
                "SELECT COALESCE(MAX(version_no), 0) + 1 FROM ai_knowledge_version WHERE source_id = ?",
                Integer.class, sourceId);
        try {
            jdbc.update("""
                    INSERT INTO ai_knowledge_version
                        (id, source_id, version_no, file_id, inline_content,
                         content_hash, status)
                    VALUES (?, ?, ?, NULL, ?, ?, 'UPLOADED')
                    """, knowledgeVersionId, sourceId, versionNo, inlineContent, contentHash);
            jdbc.update("""
                    INSERT INTO ops_index_job
                        (id, job_no, idempotency_key, job_type,
                         knowledge_version_id, stage, status, requested_by)
                    VALUES (?, ?, ?, 'KNOWLEDGE_INDEX', ?, 'PENDING', 'PENDING', ?)
                    """, indexJobId, indexJobNo, idempotencyKey, knowledgeVersionId, actorId);
        } catch (DuplicateKeyException exception) {
            throw conflict();
        }
        if (jdbc.update("""
                UPDATE ai_faq_version
                SET approved_by = ?, approved_at = ?, knowledge_version_id = ?
                WHERE id = ? AND faq_id = ? AND status = 'PENDING_REVIEW'
                  AND approved_by IS NULL AND knowledge_version_id IS NULL
                """, actorId, now, knowledgeVersionId, faqVersionId, faqId) != 1) {
            throw conflict();
        }
        bumpFaq(faqId, expectedFaqVersion);
        audit(faqId, actorId, actorRole, traceId, "FAQ_REVIEW_APPROVED",
                "PENDING_REVIEW", "INDEXING_PENDING", expectedFaqVersion, now);
        return new FaqApprovalResult(findDetail(faqId), sourceId,
                knowledgeVersionId, indexJobId, indexJobNo);
    }

    private FaqState lockFaq(long faqId, int expectedVersion, boolean requireEnabled) {
        List<FaqState> rows = jdbc.query("""
                SELECT id, faq_code, product_id, title, status, version
                FROM ai_faq WHERE id = ? AND deleted_at IS NULL FOR UPDATE
                """, (rs, row) -> new FaqState(rs.getLong("id"), rs.getString("faq_code"),
                nullableLong(rs, "product_id"), rs.getString("title"),
                rs.getString("status"), rs.getInt("version")), faqId);
        if (rows.isEmpty()) throw notFound();
        FaqState state = rows.getFirst();
        if (state.version() != expectedVersion
                || (requireEnabled && !"ENABLED".equals(state.status()))) throw conflict();
        return state;
    }

    private FaqVersionState lockVersion(long faqId, long versionId) {
        List<FaqVersionState> rows = jdbc.query("""
                SELECT id, status, created_by, approved_by, knowledge_version_id
                FROM ai_faq_version WHERE id = ? AND faq_id = ? FOR UPDATE
                """, (rs, row) -> new FaqVersionState(rs.getLong("id"), rs.getString("status"),
                rs.getLong("created_by"), nullableLong(rs, "approved_by"),
                nullableLong(rs, "knowledge_version_id")), versionId, faqId);
        if (rows.isEmpty()) throw conflict();
        return rows.getFirst();
    }

    private void bumpFaq(long faqId, int expectedVersion) {
        if (jdbc.update("UPDATE ai_faq SET version = version + 1 WHERE id = ? AND version = ?",
                faqId, expectedVersion) != 1) throw conflict();
    }

    private void audit(long faqId, long actorId, String actorRole, String traceId,
            String action, String before, String after, int faqVersion, LocalDateTime now) {
        jdbc.update("""
                INSERT INTO sys_audit_log
                    (id, trace_id, actor_user_id, actor_role_code, action_code,
                     target_type, target_id, result_code, before_json, after_json, created_at)
                VALUES (?, ?, ?, ?, ?, 'AI_FAQ', ?, 'SUCCESS',
                    JSON_OBJECT('status', ?, 'faqVersion', ?),
                    JSON_OBJECT('status', ?, 'faqVersion', ?), ?)
                """, IdWorker.getId(), traceId, actorId, actorRole, action,
                Long.toUnsignedString(faqId), before, faqVersion,
                after, faqVersion + ("FAQ_CREATED".equals(action) ? 0 : 1), now);
    }

    private FaqSummary mapSummary(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new FaqSummary(rs.getLong("id"), rs.getString("faq_code"),
                nullableLong(rs, "product_id"), rs.getString("title"), rs.getString("status"),
                rs.getInt("version"), nullableInt(rs, "active_version_no"),
                nullableInt(rs, "latest_version_no"), rs.getString("latest_version_status"),
                time(rs.getTimestamp("updated_at")));
    }

    private static Long nullableLong(java.sql.ResultSet rs, String name) throws java.sql.SQLException {
        long value = rs.getLong(name);
        return rs.wasNull() ? null : value;
    }

    private static Integer nullableInt(java.sql.ResultSet rs, String name) throws java.sql.SQLException {
        int value = rs.getInt(name);
        return rs.wasNull() ? null : value;
    }

    private static LocalDateTime time(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }

    private ApiException notFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "FAQ was not found.");
    }

    private ApiException conflict() {
        return new ApiException(ErrorCode.STATE_CONFLICT,
                "FAQ changed, is ineligible for this operation, or review separation was violated.");
    }

    private record FaqState(long id, String faqCode, Long productId,
            String title, String status, int version) { }
    private record FaqVersionState(long id, String status, long createdBy,
            Long approvedBy, Long knowledgeVersionId) { }
}
