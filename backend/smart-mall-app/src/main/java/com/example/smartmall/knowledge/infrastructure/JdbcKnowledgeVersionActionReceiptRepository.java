package com.example.smartmall.knowledge.infrastructure;

import com.example.smartmall.knowledge.domain.*;
import com.example.smartmall.shared.error.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcKnowledgeVersionActionReceiptRepository implements KnowledgeVersionActionReceiptRepository {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final JdbcTemplate jdbc;

    public JdbcKnowledgeVersionActionReceiptRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, readOnly = true, timeout = 5)
    public KnowledgeVersionActionObservation observe(long actorId, KnowledgeVersionActionConsent consent) {
        if (actorId <= 0 || consent == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "A valid actor and original confirmed action are required.");
        }
        var targets = jdbc.query("""
                SELECT v.source_id, v.status, s.version
                  FROM ai_knowledge_version v JOIN ai_knowledge_source s ON s.id=v.source_id
                 WHERE v.id=? AND s.deleted_at IS NULL
                """, (rs, row) -> new Target(rs.getLong(1), rs.getString(2), rs.getInt(3)), consent.versionId());
        if (targets.isEmpty()) throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge version was not found.");
        var target = targets.getFirst();
        String action = switch (consent.operation()) {
            case PUBLISH -> "KNOWLEDGE_VERSION_PUBLISHED";
            case ROLLBACK -> "KNOWLEDGE_VERSION_ROLLBACK";
            case DISABLE -> "KNOWLEDGE_VERSION_DISABLED";
        };
        // The existing target/time index narrows the history lookup. Never infer a receipt from current ACTIVE state.
        var rows = jdbc.query("""
                SELECT id, created_at, actor_role_code, before_json, after_json
                  FROM sys_audit_log
                 WHERE target_type='AI_KNOWLEDGE_VERSION' AND target_id=? AND actor_user_id=?
                   AND action_code=? AND result_code='SUCCESS'
                   AND JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.confirmationSha256'))=?
                   AND NULLIF(JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.reasonSha256')),'null') <=> ?
                 ORDER BY created_at DESC, id DESC LIMIT 2
                """, (rs, row) -> {
                    try {
                        return receipt(rs.getLong("id"), rs.getObject("created_at", java.time.LocalDateTime.class),
                                rs.getString("actor_role_code"), JSON.readTree(rs.getString("before_json")),
                                JSON.readTree(rs.getString("after_json")), target.sourceId(), consent);
                    } catch (JsonProcessingException | IllegalArgumentException failure) {
                        throw inconsistent();
                    }
                }, Long.toString(consent.versionId()), actorId, action, consent.confirmationSha256(), consent.reasonSha256());
        if (rows.size() > 1) throw inconsistent();
        return new KnowledgeVersionActionObservation(rows.isEmpty() ? "UNCONFIRMED" : "COMMITTED",
                rows.isEmpty() ? null : rows.getFirst(), target.status(), target.sourceVersion());
    }

    private KnowledgeVersionActionObservation.Receipt receipt(long id, java.time.LocalDateTime time, String role,
            JsonNode before, JsonNode after, long sourceId, KnowledgeVersionActionConsent consent) {
        String oldStatus = switch (consent.operation()) { case PUBLISH -> "INDEXING"; case ROLLBACK -> "DISABLED"; case DISABLE -> "ACTIVE"; };
        String newStatus = consent.operation() == KnowledgeVersionActionConsent.Operation.DISABLE ? "DISABLED" : "ACTIVE";
        if (id <= 0 || time == null || !("PLATFORM_ADMIN".equals(role) || "PRODUCT_OPERATOR".equals(role))
                || before == null || after == null || !before.isObject() || !after.isObject()
                || !oldStatus.equals(before.path("status").asText()) || !newStatus.equals(after.path("status").asText())
                || !number(before.path("sourceVersion"), consent.expectedSourceVersion())
                || !number(after.path("sourceVersion"), consent.expectedSourceVersion() + 1)
                || !consent.operation().name().equals(after.path("confirmedAction").asText())
                || !consent.confirmationSha256().equals(after.path("confirmationSha256").asText())
                || !textOrNull(after, "reason", consent.reason()) || !textOrNull(after, "reasonSha256", consent.reasonSha256())) {
            throw inconsistent();
        }
        var previous = after.get("replacedVersionId");
        if (previous == null) throw inconsistent();
        Long replaced = null;
        if (!previous.isNull()) {
            if (!previous.isTextual() || !previous.textValue().matches("[1-9][0-9]{0,18}")) throw inconsistent();
            replaced = Long.parseLong(previous.textValue());
            if (replaced == consent.versionId() || consent.operation() == KnowledgeVersionActionConsent.Operation.DISABLE) throw inconsistent();
        }
        return new KnowledgeVersionActionObservation.Receipt(id, time, new KnowledgeVersionActionResult(
                consent.versionId(), sourceId, newStatus, consent.expectedSourceVersion() + 1, replaced));
    }

    private boolean number(JsonNode value, int expected) {
        return value.isIntegralNumber() && value.canConvertToInt() && value.intValue() == expected;
    }
    private boolean textOrNull(JsonNode object, String name, String expected) {
        var value = object.get(name);
        return value != null && (expected == null ? value.isNull() : value.isTextual() && expected.equals(value.textValue()));
    }
    private ApiException inconsistent() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Knowledge action result could not be verified.");
    }
    private record Target(long sourceId, String status, int sourceVersion) { }
}
