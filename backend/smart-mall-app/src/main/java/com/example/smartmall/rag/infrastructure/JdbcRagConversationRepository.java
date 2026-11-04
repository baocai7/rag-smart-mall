package com.example.smartmall.rag.infrastructure;

import com.example.smartmall.rag.domain.ChatMessage;
import com.example.smartmall.rag.domain.ChatMessageStatus;
import com.example.smartmall.rag.domain.ChatSenderType;
import com.example.smartmall.rag.domain.ChatSession;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.RagConversationRepository;
import com.example.smartmall.rag.domain.RagFeedbackReason;
import com.example.smartmall.rag.domain.RagMessageFeedback;
import com.example.smartmall.rag.domain.RagMessageCitation;
import com.example.smartmall.rag.domain.RagMessageView;
import com.example.smartmall.rag.domain.RagOwnedAssistantStream;
import com.example.smartmall.rag.domain.GuidePlanProjection;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcRagConversationRepository implements RagConversationRepository {

    // Worker status/error updates replace their own metadata but cannot erase or rewrite the admitted guide snapshot.
    private static final String TRANSITION_METADATA = """
            CASE WHEN JSON_CONTAINS_PATH(metadata_json,'one','$.guideTurnId') THEN
              JSON_SET(COALESCE(CAST(? AS JSON),JSON_OBJECT()),
                '$.guideTurnId',JSON_EXTRACT(metadata_json,'$.guideTurnId'),
                '$.guideSlots',JSON_EXTRACT(metadata_json,'$.guideSlots'),
                '$.guideRound',JSON_EXTRACT(metadata_json,'$.guideRound'),
                '$.guideRevision',JSON_EXTRACT(metadata_json,'$.guideRevision'))
            ELSE CAST(? AS JSON) END
            """;

    private final JdbcTemplate jdbc;
    private final GuidePlanSnapshotReader guidePlans;

    public JdbcRagConversationRepository(JdbcTemplate jdbc,GuidePlanSnapshotReader guidePlans) {
        this.jdbc = jdbc;
        this.guidePlans = guidePlans;
    }

    @Override
    public boolean canManageOwnSession(long actorId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='ai-session:manage-own'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    @Override
    public ChatSession createSession(long id, String sessionNo, ConversationOwner owner, Long productId,
            String title, LocalDateTime now, LocalDateTime expiresAt) {
        jdbc.update("""
                INSERT INTO ai_chat_session
                    (id, session_no, user_id, guest_key_hash, product_id, title, status,
                     last_message_at, expires_at, version, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?, 0, ?, ?)
                """, id, sessionNo, owner.userId(), owner.guestKeyHashCopy(), productId, title,
                Timestamp.valueOf(now), Timestamp.valueOf(expiresAt), Timestamp.valueOf(now),
                Timestamp.valueOf(now));
        return findById(id).orElseThrow(() -> new IllegalStateException("Conversation session was not created."));
    }

    @Override
    public Optional<ChatSession> findOwnedActiveSessionForUpdate(long sessionId, ConversationOwner owner,
            LocalDateTime now) {
        String sql = """
                SELECT id, session_no, user_id, product_id, title, status, last_message_at,
                       expires_at, version, created_at, updated_at
                  FROM ai_chat_session
                 WHERE id = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                   AND (expires_at IS NULL OR expires_at > ?)
                """;
        if (owner.userId() != null) {
            sql += " AND user_id = ? AND guest_key_hash IS NULL FOR UPDATE";
            return jdbc.query(sql, resultSet -> resultSet.next()
                    ? Optional.of(mapSession(resultSet)) : Optional.empty(), sessionId,
                    Timestamp.valueOf(now), owner.userId());
        }
        sql += " AND user_id IS NULL AND guest_key_hash = ? FOR UPDATE";
        return jdbc.query(sql, resultSet -> resultSet.next()
                ? Optional.of(mapSession(resultSet)) : Optional.empty(), sessionId,
                Timestamp.valueOf(now), owner.guestKeyHashCopy());
    }

    @Override
    public Optional<ChatSession> findOwnedActiveSessionForUpdate(String sessionNo, ConversationOwner owner,
            LocalDateTime now) {
        String sql = """
                SELECT id, session_no, user_id, product_id, title, status, last_message_at,
                       expires_at, version, created_at, updated_at
                  FROM ai_chat_session
                 WHERE session_no = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                   AND (expires_at IS NULL OR expires_at > ?)
                """;
        if (owner.userId() != null) {
            sql += " AND user_id = ? AND guest_key_hash IS NULL FOR UPDATE";
            return jdbc.query(sql, resultSet -> resultSet.next()
                    ? Optional.of(mapSession(resultSet)) : Optional.empty(), sessionNo,
                    Timestamp.valueOf(now), owner.userId());
        }
        sql += " AND user_id IS NULL AND guest_key_hash = ? FOR UPDATE";
        return jdbc.query(sql, resultSet -> resultSet.next()
                ? Optional.of(mapSession(resultSet)) : Optional.empty(), sessionNo,
                Timestamp.valueOf(now), owner.guestKeyHashCopy());
    }

    @Override
    public List<ChatSession> findOwnedActiveSessions(ConversationOwner owner, int limit) {
        String ownerPredicate = owner.userId() != null
                ? "user_id = ? AND guest_key_hash IS NULL"
                : "user_id IS NULL AND guest_key_hash = ?";
        String sql = """
                SELECT id, session_no, user_id, product_id, title, status, last_message_at,
                       expires_at, version, created_at, updated_at
                  FROM ai_chat_session
                 WHERE status = 'ACTIVE' AND deleted_at IS NULL
                   AND (expires_at IS NULL OR expires_at > UTC_TIMESTAMP(3))
                """ + " AND " + ownerPredicate
                + " ORDER BY last_message_at DESC, id DESC LIMIT ?";
        Object ownerValue = owner.userId() != null ? owner.userId() : owner.guestKeyHashCopy();
        return jdbc.query(sql, (resultSet, rowNum) -> mapSession(resultSet), ownerValue, limit);
    }

    @Override
    public boolean softDeleteOwnedSession(String sessionNo, ConversationOwner owner, LocalDateTime now) {
        String ownerPredicate = owner.userId() != null
                ? "user_id = ? AND guest_key_hash IS NULL"
                : "user_id IS NULL AND guest_key_hash = ?";
        String sql = "UPDATE ai_chat_session SET status = 'DELETED', deleted_at = ?, updated_at = ?"
                + " WHERE session_no = ? AND status <> 'DELETED' AND deleted_at IS NULL AND " + ownerPredicate;
        Object ownerValue = owner.userId() != null ? owner.userId() : owner.guestKeyHashCopy();
        Object[] args = owner.userId() != null
                ? new Object[] { Timestamp.valueOf(now), Timestamp.valueOf(now), sessionNo, ownerValue }
                : new Object[] { Timestamp.valueOf(now), Timestamp.valueOf(now), sessionNo, ownerValue };
        return jdbc.update(sql, args) == 1;
    }

    @Override
    @Transactional
    public boolean claimGuestSession(String sessionNo, ConversationOwner guestOwner, long userId,
            String traceId, LocalDateTime now) {
        int updated = jdbc.update("""
                UPDATE ai_chat_session
                   SET user_id = ?, guest_key_hash = NULL, version = version + 1, updated_at = ?
                 WHERE session_no = ? AND user_id IS NULL AND guest_key_hash = ?
                   AND status = 'ACTIVE' AND deleted_at IS NULL
                   AND (expires_at IS NULL OR expires_at > ?)
                """, userId, Timestamp.valueOf(now), sessionNo, guestOwner.guestKeyHashCopy(),
                Timestamp.valueOf(now));
        if (updated != 1) {
            return false;
        }
        jdbc.update("""
                UPDATE ai_message_feedback f
                  JOIN ai_chat_message m ON m.id = f.message_id
                  JOIN ai_chat_session s ON s.id = m.session_id
                   SET f.user_id = ?, f.guest_key_hash = NULL
                 WHERE s.session_no = ? AND s.user_id = ?
                   AND f.user_id IS NULL AND f.guest_key_hash = ?
                """, userId, sessionNo, userId, guestOwner.guestKeyHashCopy());
        jdbc.update("""
                INSERT INTO sys_audit_log
                  (id, trace_id, actor_user_id, actor_role_code, action_code,
                   target_type, target_id, result_code, before_json, after_json, created_at)
                VALUES (?, ?, ?, 'CUSTOMER', 'RAG_SESSION_CLAIMED', 'AI_CHAT_SESSION', ?,
                        'SUCCESS', CAST(? AS JSON), CAST(? AS JSON), ?)
                """, IdWorker.getId(), traceId, userId, sessionNo,
                "{\"owner\":\"guest\"}", "{\"owner\":\"user\"}", Timestamp.valueOf(now));
        return true;
    }

    @Override
    public List<RagMessageView> findOwnedMessages(String sessionNo, ConversationOwner owner, int limit,
            LocalDateTime now) {
        String ownerPredicate = owner.userId() != null
                ? "s.user_id = ? AND s.guest_key_hash IS NULL"
                : "s.user_id IS NULL AND s.guest_key_hash = ?";
        String sql = """
                SELECT m.message_no, m.sequence_no, m.sender_type, m.content, m.status, m.created_at, m.guide_plan_json, m.guide_round,
                       c.id AS citation_id, c.ordinal AS citation_ordinal, c.source_title_snapshot,
                       c.source_version_snapshot, c.page_no, c.quote_snapshot, c.product_id
                  FROM (
                       SELECT m.id, m.message_no, m.sequence_no, m.sender_type, m.content, m.status, m.created_at,
                              CASE WHEN m.sender_type='ASSISTANT' AND m.status='COMPLETED' THEN
                                CASE WHEN CHAR_LENGTH(CAST(JSON_EXTRACT(m.metadata_json,'$.guidePlan') AS CHAR))>16000 THEN '!'
                                     ELSE CAST(JSON_EXTRACT(m.metadata_json,'$.guidePlan') AS CHAR) END
                              END AS guide_plan_json,
                              CASE WHEN m.sender_type='ASSISTANT' AND m.status='COMPLETED'
                                   THEN CAST(JSON_EXTRACT(m.metadata_json,'$.guideRound') AS CHAR) END AS guide_round
                         FROM ai_chat_message m
                         JOIN ai_chat_session s ON s.id = m.session_id
                        WHERE s.session_no = ? AND s.status = 'ACTIVE' AND s.deleted_at IS NULL
                          AND (s.expires_at IS NULL OR s.expires_at > ?)
                          AND m.deleted_at IS NULL AND
                """ + ownerPredicate + """
                        ORDER BY m.sequence_no ASC
                        LIMIT ?
                  ) m
                  LEFT JOIN ai_message_citation c ON c.message_id = m.id
                 ORDER BY m.sequence_no ASC, c.ordinal ASC
                """;
        Object ownerValue = owner.userId() != null ? owner.userId() : owner.guestKeyHashCopy();
        Object[] args = {sessionNo, Timestamp.valueOf(now), ownerValue, limit};
        Map<String, MessageViewBuilder> views = new LinkedHashMap<>();
        jdbc.query(sql, args, resultSet -> {
            String messageNo = resultSet.getString("message_no");
            int sequenceNo = resultSet.getInt("sequence_no");
            ChatSenderType senderType = ChatSenderType.valueOf(resultSet.getString("sender_type"));
            String content = resultSet.getString("content");
            ChatMessageStatus status = ChatMessageStatus.valueOf(resultSet.getString("status"));
            LocalDateTime createdAt = resultSet.getTimestamp("created_at").toLocalDateTime();
            String guidePlan=resultSet.getString("guide_plan_json"),guideRound=resultSet.getString("guide_round");
            MessageViewBuilder builder = views.computeIfAbsent(messageNo, ignored -> new MessageViewBuilder(
                    messageNo, sequenceNo, senderType, content, status, createdAt,guidePlans.read(guidePlan,guideRound)));
            long citationId = resultSet.getLong("citation_id");
            if (!resultSet.wasNull()) {
                builder.citations.add(new RagMessageCitation(citationId, resultSet.getInt("citation_ordinal"),
                        resultSet.getString("source_title_snapshot"),
                        nullableInteger(resultSet.getObject("source_version_snapshot")),
                        nullableInteger(resultSet.getObject("page_no")), resultSet.getString("quote_snapshot"),
                        nullableLong(resultSet.getObject("product_id"))));
            }
        });
        return views.values().stream().map(MessageViewBuilder::build).toList();
    }

    @Override
    public Optional<RagOwnedAssistantStream> findOwnedAssistantStream(String traceId,
            ConversationOwner owner, LocalDateTime now) {
        String ownerPredicate = owner.userId() != null
                ? " s.user_id = ? AND s.guest_key_hash IS NULL"
                : " s.user_id IS NULL AND s.guest_key_hash = ?";
        String sql = """
                SELECT m.trace_id, s.session_no, m.message_no, m.status
                  FROM ai_chat_message m
                  JOIN ai_chat_session s ON s.id = m.session_id
                 WHERE m.trace_id = ? AND m.sender_type = 'ASSISTANT'
                   AND m.deleted_at IS NULL AND s.status <> 'DELETED' AND s.deleted_at IS NULL
                   AND (s.expires_at IS NULL OR s.expires_at > ?)
                   AND""" + ownerPredicate + " LIMIT 1";
        Object ownerValue = owner.userId() != null ? owner.userId() : owner.guestKeyHashCopy();
        return jdbc.query(sql, resultSet -> resultSet.next()
                ? Optional.of(new RagOwnedAssistantStream(resultSet.getString("trace_id"),
                        resultSet.getString("session_no"), resultSet.getString("message_no"),
                        ChatMessageStatus.valueOf(resultSet.getString("status"))))
                : Optional.empty(), traceId, Timestamp.valueOf(now), ownerValue);
    }

    @Override
    @Transactional
    public RagMessageFeedback saveOwnedFeedback(String messageNo, ConversationOwner owner, int rating,
            RagFeedbackReason reason, String comment, LocalDateTime now) {
        var target = jdbc.query("SELECT id, message_no, session_id FROM ai_chat_message WHERE message_no = ?",
                resultSet -> resultSet.next() ? new MessageTarget(resultSet.getLong("id"),
                        resultSet.getString("message_no"), resultSet.getLong("session_id")) : null, messageNo);
        // Lock the session before the message, in the same order as claim/delete/append.
        // A concurrent claim cannot authorize a late write with the old guest proof.
        if (target == null || findOwnedActiveSessionForUpdate(target.sessionId(), owner, now).isEmpty()
                || jdbc.queryForList("""
                        SELECT id FROM ai_chat_message WHERE id = ? AND session_id = ?
                          AND sender_type = 'ASSISTANT' AND status = 'COMPLETED'
                          AND deleted_at IS NULL FOR UPDATE
                        """, Long.class, target.messageId(), target.sessionId()).isEmpty()) {
            throw new com.example.smartmall.shared.error.ApiException(
                    com.example.smartmall.shared.error.ErrorCode.RESOURCE_NOT_FOUND,
                    "Assistant message was not found.");
        }
        jdbc.update("""
                INSERT INTO ai_message_feedback
                    (id, message_id, user_id, guest_key_hash, rating, reason_code, comment, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE user_id = VALUES(user_id), guest_key_hash = VALUES(guest_key_hash),
                    rating = VALUES(rating), reason_code = VALUES(reason_code),
                    comment = VALUES(comment)
                """, IdWorker.getId(), target.messageId(), owner.userId(), owner.guestKeyHashCopy(), rating,
                reason == null ? null : reason.name(), comment, Timestamp.valueOf(now));
        String feedbackOwner = owner.userId() != null
                ? "f.user_id = ? AND f.guest_key_hash IS NULL"
                : "f.user_id IS NULL AND f.guest_key_hash = ?";
        Object ownerValue = owner.userId() != null ? owner.userId() : owner.guestKeyHashCopy();
        return jdbc.query("""
                SELECT f.id, f.message_id, f.user_id, f.rating, f.reason_code, f.comment, f.created_at
                  FROM ai_message_feedback f
                 WHERE f.message_id = ? AND
                """ + feedbackOwner, resultSet -> resultSet.next() ? new RagMessageFeedback(
                resultSet.getLong("id"), target.messageNo(), resultSet.getLong("message_id"),
                resultSet.getObject("user_id", Long.class), resultSet.getInt("rating"),
                resultSet.getString("reason_code") == null ? null
                        : RagFeedbackReason.valueOf(resultSet.getString("reason_code")),
                resultSet.getString("comment"), resultSet.getTimestamp("created_at").toLocalDateTime()) : null,
                target.messageId(), ownerValue);
    }

    private record MessageTarget(long messageId, String messageNo, long sessionId) { }

    @Override
    public ChatMessage appendMessage(long messageId, String messageNo, ChatSession session,
            ChatSenderType senderType, Long senderUserId, String content, byte[] contentHash,
            ChatMessageStatus status, String traceId, int tokenCount, String metadataJson,
            LocalDateTime now) {
        Integer nextSequence = jdbc.queryForObject(
                "SELECT COALESCE(MAX(sequence_no), -1) + 1 FROM ai_chat_message WHERE session_id = ?",
                Integer.class, session.id());
        int sequence = nextSequence == null ? 0 : nextSequence;
        jdbc.update("""
                INSERT INTO ai_chat_message
                    (id, message_no, session_id, sequence_no, sender_type, sender_user_id,
                     content, content_hash, status, trace_id, token_count, metadata_json, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS JSON), ?)
                """, messageId, messageNo, session.id(), sequence, senderType.name(), senderUserId,
                content, contentHash, status.name(), traceId, tokenCount, metadataJson,
                Timestamp.valueOf(now));
        if (jdbc.update("""
                UPDATE ai_chat_session
                   SET last_message_at = ?, version = version + 1, updated_at = ?
                 WHERE id = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                """, Timestamp.valueOf(now), Timestamp.valueOf(now), session.id()) != 1) {
            throw new IllegalStateException("Conversation session was changed while appending a message.");
        }
        return new ChatMessage(messageId, messageNo, session.id(), sequence, senderType, senderUserId,
                content, status, traceId, tokenCount, metadataJson, now);
    }

    @Override
    public boolean transitionMessage(String messageNo, ChatMessageStatus expectedStatus,
            ChatMessageStatus nextStatus, String content, byte[] contentHash, int tokenCount,
            String metadataJson, LocalDateTime now) {
        return jdbc.update("""
                UPDATE ai_chat_message
                   SET content = ?, content_hash = ?, status = ?, token_count = ?,
                       metadata_json = %s
                 WHERE message_no = ? AND status = ? AND deleted_at IS NULL
                """.formatted(TRANSITION_METADATA), content, contentHash, nextStatus.name(), tokenCount, metadataJson, metadataJson,
                messageNo, expectedStatus.name()) == 1;
    }

    @Override
    public int failStaleAssistantMessages(LocalDateTime createdBefore, int limit, String content,
            byte[] contentHash, String metadataJson) {
        return jdbc.update("""
                UPDATE ai_chat_message
                   SET content = ?, content_hash = ?, status = 'FAILED', token_count = 0,
                       metadata_json = %s
                 WHERE sender_type = 'ASSISTANT'
                   AND status IN ('PENDING', 'STREAMING')
                   AND created_at < ? AND deleted_at IS NULL
                 ORDER BY created_at, id
                 LIMIT ?
                """.formatted(TRANSITION_METADATA), content, contentHash, metadataJson, metadataJson, Timestamp.valueOf(createdBefore), limit);
    }

    @Override
    public Optional<ChatMessage> findGuideAssistant(long sessionId,String messageNo) {
        return jdbc.query("""
                SELECT id,message_no,session_id,sequence_no,sender_type,sender_user_id,content,status,
                       trace_id,token_count,metadata_json,created_at
                  FROM ai_chat_message WHERE session_id=? AND message_no=? AND sender_type='ASSISTANT' AND deleted_at IS NULL
                """,(rs,row)->new ChatMessage(rs.getLong("id"),rs.getString("message_no"),rs.getLong("session_id"),
                rs.getInt("sequence_no"),ChatSenderType.valueOf(rs.getString("sender_type")),nullableLong(rs.getObject("sender_user_id")),
                rs.getString("content"),ChatMessageStatus.valueOf(rs.getString("status")),rs.getString("trace_id"),rs.getInt("token_count"),
                rs.getString("metadata_json"),toLocalDateTime(rs.getTimestamp("created_at"))),sessionId,messageNo).stream().findFirst();
    }

    private Optional<ChatSession> findById(long id) {
        return jdbc.query("""
                SELECT id, session_no, user_id, product_id, title, status, last_message_at,
                       expires_at, version, created_at, updated_at
                  FROM ai_chat_session WHERE id = ?
                """, resultSet -> resultSet.next()
                ? Optional.of(mapSession(resultSet)) : Optional.empty(), id);
    }

    private ChatSession mapSession(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        return new ChatSession(resultSet.getLong("id"), resultSet.getString("session_no"),
                nullableLong(resultSet.getObject("user_id")), nullableLong(resultSet.getObject("product_id")),
                resultSet.getString("title"), resultSet.getString("status"),
                toLocalDateTime(resultSet.getTimestamp("last_message_at")),
                toLocalDateTime(resultSet.getTimestamp("expires_at")), resultSet.getInt("version"),
                toLocalDateTime(resultSet.getTimestamp("created_at")),
                toLocalDateTime(resultSet.getTimestamp("updated_at")));
    }

    private static Long nullableLong(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    private static Integer nullableInteger(Object value) {
        return value == null ? null : ((Number) value).intValue();
    }

    private static final class MessageViewBuilder {
        private final String messageNo;
        private final int sequenceNo;
        private final ChatSenderType senderType;
        private final String content;
        private final ChatMessageStatus status;
        private final LocalDateTime createdAt;
        private final GuidePlanProjection guidePlan;
        private final List<RagMessageCitation> citations = new ArrayList<>();

        private MessageViewBuilder(String messageNo, int sequenceNo, ChatSenderType senderType, String content,
                ChatMessageStatus status, LocalDateTime createdAt,GuidePlanProjection guidePlan) {
            this.messageNo = messageNo;
            this.sequenceNo = sequenceNo;
            this.senderType = senderType;
            this.content = content;
            this.status = status;
            this.createdAt = createdAt;
            this.guidePlan = guidePlan;
        }

        private RagMessageView build() {
            return new RagMessageView(messageNo, sequenceNo, senderType, content, status, createdAt, citations,guidePlan);
        }
    }

    private static LocalDateTime toLocalDateTime(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }
}
