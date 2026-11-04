package com.example.smartmall.rag.domain;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface RagConversationRepository {

    boolean canManageOwnSession(long actorId);

    ChatSession createSession(long id, String sessionNo, ConversationOwner owner, Long productId,
            String title, LocalDateTime now, LocalDateTime expiresAt);

    Optional<ChatSession> findOwnedActiveSessionForUpdate(long sessionId, ConversationOwner owner,
            LocalDateTime now);

    Optional<ChatSession> findOwnedActiveSessionForUpdate(String sessionNo, ConversationOwner owner,
            LocalDateTime now);

    List<ChatSession> findOwnedActiveSessions(ConversationOwner owner, int limit);

    boolean softDeleteOwnedSession(String sessionNo, ConversationOwner owner, LocalDateTime now);

    boolean claimGuestSession(String sessionNo, ConversationOwner guestOwner, long userId,
            String traceId, LocalDateTime now);

    List<RagMessageView> findOwnedMessages(String sessionNo, ConversationOwner owner, int limit,
            LocalDateTime now);

    Optional<RagOwnedAssistantStream> findOwnedAssistantStream(String traceId,
            ConversationOwner owner, LocalDateTime now);

    /** Only under the already acquired current session ownership lock. */
    Optional<ChatMessage> findGuideAssistant(long sessionId, String messageNo);

    RagMessageFeedback saveOwnedFeedback(String messageNo, ConversationOwner owner, int rating,
            RagFeedbackReason reason, String comment, LocalDateTime now);

    ChatMessage appendMessage(long messageId, String messageNo, ChatSession session,
            ChatSenderType senderType, Long senderUserId, String content, byte[] contentHash,
            ChatMessageStatus status, String traceId, int tokenCount, String metadataJson,
            LocalDateTime now);

    /** Advances one generated assistant message without exposing an arbitrary message update API. */
    boolean transitionMessage(String messageNo, ChatMessageStatus expectedStatus,
            ChatMessageStatus nextStatus, String content, byte[] contentHash, int tokenCount,
            String metadataJson, LocalDateTime now);

    /** Fails abandoned assistant work after the configured stream deadline and recovery grace. */
    int failStaleAssistantMessages(LocalDateTime createdBefore, int limit, String content,
            byte[] contentHash, String metadataJson);
}
