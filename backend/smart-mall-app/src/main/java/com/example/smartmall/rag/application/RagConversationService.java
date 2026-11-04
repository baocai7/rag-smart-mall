package com.example.smartmall.rag.application;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.rag.domain.ChatMessage;
import com.example.smartmall.rag.domain.ChatMessageStatus;
import com.example.smartmall.rag.domain.ChatSenderType;
import com.example.smartmall.rag.domain.ChatSession;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.RagConversationRepository;
import com.example.smartmall.rag.domain.RagFeedbackReason;
import com.example.smartmall.rag.domain.RagMessageFeedback;
import com.example.smartmall.rag.domain.RagMessageView;
import com.example.smartmall.rag.domain.RagOwnedAssistantStream;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Transactional owner/sequence boundary for RAG conversations. It does not call Chat or Embedding. */
@Service
public class RagConversationService {

    private static final Duration SESSION_TTL = Duration.ofDays(30);
    private static final int MAX_CONTENT_LENGTH = 100_000;
    private static final int MAX_METADATA_LENGTH = 16_000;
    private static final java.util.regex.Pattern SESSION_NO =
            java.util.regex.Pattern.compile("[0-9A-HJKMNP-TV-Z]{26}");

    private final RagConversationRepository repository;
    private final TraceIdGenerator idGenerator;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final CurrentPrincipalProvider principals;

    public RagConversationService(RagConversationRepository repository, TraceIdGenerator idGenerator,
            ObjectMapper objectMapper, Clock clock, CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.idGenerator = idGenerator;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.principals = principals;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ChatSession createSession(ConversationOwner owner, String productId, String title) {
        requireOwner(owner);
        Long parsedProductId = parseProductId(productId);
        String normalizedTitle = normalizeTitle(title);
        LocalDateTime now = utcNow();
        if (owner.isGuest()) {
            return repository.createSession(IdWorker.getId(), idGenerator.next(), owner, parsedProductId,
                    normalizedTitle, now, now.plus(SESSION_TTL));
        }
        try {
            long actor = authorize();
            if (owner.userId() == null || actor != owner.userId()) {
                throw denied();
            }
            ChatSession created = repository.createSession(IdWorker.getId(), idGenerator.next(), owner,
                    parsedProductId, normalizedTitle, now, now.plus(SESSION_TTL));
            recheck(actor);
            return created;
        } catch (DataAccessException | TransactionException exception) {
            throw createUnavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5, readOnly = true)
    public List<ChatSession> listSessions(ConversationOwner owner, int limit) {
        requireOwner(owner);
        if (limit < 1 || limit > 50) {
            throw validation("limit must be between 1 and 50.");
        }
        if (owner.isGuest()) {
            return repository.findOwnedActiveSessions(owner, limit);
        }
        try {
            long actor = authorize();
            if (owner.userId() == null || actor != owner.userId()) {
                throw denied();
            }
            List<ChatSession> sessions = repository.findOwnedActiveSessions(owner, limit);
            recheck(actor);
            return sessions;
        } catch (DataAccessException | TransactionException exception) {
            throw listUnavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5, readOnly = true)
    public List<RagMessageView> listMessages(String sessionId, ConversationOwner owner, int limit) {
        requireOwner(owner);
        if (limit < 1 || limit > 100) {
            throw validation("limit must be between 1 and 100.");
        }
        String sessionNo = parseSessionNo(sessionId);
        if (owner.isGuest()) {
            return repository.findOwnedMessages(sessionNo, owner, limit + 1, utcNow());
        }
        try {
            long actor = authorize();
            if (owner.userId() == null || actor != owner.userId()) {
                throw denied();
            }
            List<RagMessageView> messages = repository.findOwnedMessages(sessionNo, owner, limit + 1, utcNow());
            recheck(actor);
            return messages;
        } catch (DataAccessException | TransactionException exception) {
            throw messagesUnavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5, readOnly = true)
    public RagOwnedAssistantStream findOwnedAssistantStream(String traceId, ConversationOwner owner) {
        requireOwner(owner);
        String normalizedTraceId = parseTraceId(traceId);
        if (owner.isGuest()) {
            return repository.findOwnedAssistantStream(normalizedTraceId, owner, utcNow())
                    .orElseThrow(this::streamNotFound);
        }
        try {
            long actor = authorize();
            if (owner.userId() == null || actor != owner.userId()) {
                throw denied();
            }
            var found = repository.findOwnedAssistantStream(normalizedTraceId, owner, utcNow());
            if (found.isEmpty()) {
                recheck(actor);
                throw streamNotFound();
            }
            recheck(actor);
            return found.get();
        } catch (DataAccessException | TransactionException exception) {
            throw streamUnavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    public void deleteSession(String sessionId, ConversationOwner owner) {
        requireOwner(owner);
        String sessionNo = parseSessionNo(sessionId);
        if (owner.isGuest()) {
            if (!repository.softDeleteOwnedSession(sessionNo, owner, utcNow())) {
                throw sessionNotFound();
            }
            return;
        }
        try {
            long actor = authorize();
            if (owner.userId() == null || actor != owner.userId()) {
                throw denied();
            }
            if (!repository.softDeleteOwnedSession(sessionNo, owner, utcNow())) {
                recheck(actor);
                throw sessionNotFound();
            }
            recheck(actor);
        } catch (DataAccessException | TransactionException exception) {
            throw deleteUnavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    public void claimSession(String sessionId, ConversationOwner guestOwner, ConversationOwner userOwner) {
        if (guestOwner == null || !guestOwner.isGuest()) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "A valid guest conversation owner is required.");
        }
        if (userOwner == null || userOwner.isGuest() || userOwner.userId() == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required to claim a conversation.");
        }
        String sessionNo = parseSessionNo(sessionId);
        try {
            long actor = authorize();
            if (actor != userOwner.userId()) {
                throw denied();
            }
            if (!repository.claimGuestSession(sessionNo, guestOwner, actor, idGenerator.next(), utcNow())) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Conversation session was not found.");
            }
            recheck(actor);
        } catch (DataAccessException | TransactionException exception) {
            throw writeUnavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    public RagMessageFeedback saveFeedback(String messageId, ConversationOwner owner, int rating,
            String reason, String comment) {
        requireOwner(owner);
        String normalizedMessageId = parseMessageNo(messageId);
        if (rating != -1 && rating != 1) {
            throw validation("rating must be -1 or 1.");
        }
        RagFeedbackReason normalizedReason = parseFeedbackReason(reason);
        String normalizedComment = normalizeComment(comment);
        if (owner.isGuest()) {
            return repository.saveOwnedFeedback(normalizedMessageId, owner, rating, normalizedReason,
                    normalizedComment, utcNow());
        }
        try {
            long actor = authorize();
            if (owner.userId() == null || actor != owner.userId()) {
                throw denied();
            }
            RagMessageFeedback saved;
            try {
                saved = repository.saveOwnedFeedback(normalizedMessageId, owner, rating, normalizedReason,
                        normalizedComment, utcNow());
            } catch (ApiException exception) {
                if (exception.errorCode() == ErrorCode.RESOURCE_NOT_FOUND) {
                    recheck(actor);
                }
                throw exception;
            }
            recheck(actor);
            return saved;
        } catch (DataAccessException | TransactionException exception) {
            throw feedbackUnavailable();
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ChatMessage appendMessage(String sessionId, ConversationOwner owner,
            ChatSenderType senderType, String content, ChatMessageStatus status, String traceId,
            int tokenCount, String metadataJson) {
        requireOwner(owner);
        String parsedSessionNo = parseSessionNo(sessionId);
        if (senderType == null) {
            throw validation("senderType is required.");
        }
        String normalizedContent = normalizeContent(content);
        if (tokenCount < 0 || tokenCount > 1_000_000) {
            throw validation("tokenCount must be between 0 and 1000000.");
        }
        String normalizedTraceId = normalizeTraceId(traceId);
        String normalizedMetadata = normalizeMetadata(metadataJson);
        Long senderUserId = senderType == ChatSenderType.USER && owner.userId() != null
                ? owner.userId() : null;
        if (senderType == ChatSenderType.USER && owner.isGuest()) {
            senderUserId = null;
        }
        ChatMessageStatus normalizedStatus = status == null ? ChatMessageStatus.COMPLETED : status;
        LocalDateTime now = utcNow();
        ChatSession session = lockedOwnedSession(parsedSessionNo, owner, now);
        ChatMessage written = repository.appendMessage(IdWorker.getId(), idGenerator.next(), session, senderType,
                senderUserId, normalizedContent, sha256(normalizedContent), normalizedStatus,
                normalizedTraceId, tokenCount, normalizedMetadata, now);
        recheckAfterWrite(owner);
        return written;
    }

    /** Creates the empty PENDING assistant row used by the asynchronous stream worker. */
    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ChatMessage appendPendingAssistant(String sessionId, ConversationOwner owner, String traceId) {
        return appendPendingAssistant(sessionId, owner, traceId, null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ChatMessage appendPendingAssistant(String sessionId, ConversationOwner owner, String traceId, String metadataJson) {
        requireOwner(owner);
        String parsedSessionNo = parseSessionNo(sessionId);
        String normalizedTraceId = normalizeTraceId(traceId);
        LocalDateTime now = utcNow();
        ChatSession session = lockedOwnedSession(parsedSessionNo, owner, now);
        String messageNo = idGenerator.next();
        ChatMessage written = repository.appendMessage(IdWorker.getId(), messageNo, session, ChatSenderType.ASSISTANT,
                null, "", sha256(""), ChatMessageStatus.PENDING, normalizedTraceId, 0, normalizeMetadata(metadataJson), now);
        recheckAfterWrite(owner);
        return written;
    }

    /**
     * Claims PENDING to STREAMING for ordinary model chat before the worker starts.
     * Guests stay on cookie ownership. Logged-in customers recheck current DB session permission.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ChatMessage claimOrdinaryGeneration(String sessionId, String messageNo, ConversationOwner owner) {
        requireOwner(owner);
        String parsedSessionNo = parseSessionNo(sessionId);
        String parsedMessageNo = parseMessageNo(messageNo);
        LocalDateTime now = utcNow();
        if (owner.isGuest()) {
            ChatSession session = repository.findOwnedActiveSessionForUpdate(parsedSessionNo, owner, now)
                    .orElseThrow(this::sessionNotFound);
            return claimPendingAssistant(session, parsedMessageNo, now);
        }
        try {
            long actor = authorize();
            if (owner.userId() == null || actor != owner.userId()) {
                throw denied();
            }
            var found = repository.findOwnedActiveSessionForUpdate(parsedSessionNo, owner, now);
            if (found.isEmpty()) {
                recheck(actor);
                throw sessionNotFound();
            }
            recheck(actor);
            ChatMessage claimed;
            try {
                claimed = claimPendingAssistant(found.get(), parsedMessageNo, now);
            } catch (ApiException exception) {
                if (exception.errorCode() == ErrorCode.RESOURCE_NOT_FOUND) {
                    recheck(actor);
                }
                throw exception;
            }
            recheck(actor);
            return claimed;
        } catch (DataAccessException | TransactionException exception) {
            throw generationUnavailable();
        }
    }

    private ChatMessage claimPendingAssistant(ChatSession session, String messageNo, LocalDateTime now) {
        ChatMessage assistant = repository.findGuideAssistant(session.id(), messageNo)
                .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Assistant message was not found."));
        if (assistant.status() != ChatMessageStatus.PENDING) {
            return assistant;
        }
        if (!repository.transitionMessage(messageNo, ChatMessageStatus.PENDING, ChatMessageStatus.STREAMING,
                "", sha256(""), 0, null, now)) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "Assistant message state changed before the worker update.");
        }
        return assistant;
    }

    /** Performs a guarded state transition for a worker-owned assistant message. */
    @Transactional
    public void transitionAssistantMessage(String messageNo, ChatMessageStatus expectedStatus,
            ChatMessageStatus nextStatus, String content, int tokenCount, String metadataJson) {
        String parsedMessageNo = parseMessageNo(messageNo);
        if (expectedStatus == null || nextStatus == null || content == null
                || content.length() > MAX_CONTENT_LENGTH || tokenCount < 0 || tokenCount > 1_000_000) {
            throw validation("assistant message transition is invalid.");
        }
        String normalizedMetadata = normalizeMetadata(metadataJson);
        if (!repository.transitionMessage(parsedMessageNo, expectedStatus, nextStatus, content,
                sha256(content), tokenCount, normalizedMetadata, utcNow())) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "Assistant message state changed before the worker update.");
        }
    }

    private void requireOwner(ConversationOwner owner) {
        if (owner == null) {
            throw validation("conversation owner is required.");
        }
    }

    private Long parseProductId(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return parseId(value, "productId");
    }

    private long parseId(String value, String field) {
        try {
            long id = Long.parseUnsignedLong(value == null ? "" : value.trim());
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException exception) {
            throw validation(field + " must be a positive integer within the supported ID range.");
        }
    }

    private String parseSessionNo(String value) {
        String sessionNo = value == null ? "" : value.strip().toUpperCase(java.util.Locale.ROOT);
        if (!SESSION_NO.matcher(sessionNo).matches()) {
            throw validation("sessionId must be a valid session identifier.");
        }
        return sessionNo;
    }

    private String parseMessageNo(String value) {
        String messageNo = value == null ? "" : value.strip().toUpperCase(java.util.Locale.ROOT);
        if (!SESSION_NO.matcher(messageNo).matches()) {
            throw validation("messageId must be a valid message identifier.");
        }
        return messageNo;
    }

    private String normalizeTitle(String value) {
        String title = value == null || value.isBlank() ? "New session" : value.strip();
        if (title.isEmpty() || title.length() > 255) {
            throw validation("title must contain 1 to 255 characters.");
        }
        return title;
    }

    private String normalizeContent(String value) {
        if (value == null || value.isBlank() || value.strip().length() > MAX_CONTENT_LENGTH) {
            throw validation("content must contain 1 to 100000 characters.");
        }
        return value.strip();
    }

    private String normalizeTraceId(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String traceId = value.strip();
        if (!traceId.matches("[0-9A-HJKMNP-TV-Z]{26}")) {
            throw validation("traceId must be a valid ULID.");
        }
        return traceId;
    }

    private String parseTraceId(String value) {
        String traceId = value == null ? "" : value.strip().toUpperCase(java.util.Locale.ROOT);
        if (!traceId.matches("[0-9A-HJKMNP-TV-Z]{26}")) {
            throw validation("traceId must be a valid ULID.");
        }
        return traceId;
    }

    private String normalizeMetadata(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String metadata = value.strip();
        if (metadata.length() > MAX_METADATA_LENGTH) {
            throw validation("metadataJson must not exceed 16000 characters.");
        }
        try {
            JsonNode node = objectMapper.readTree(metadata);
            if (node == null || !node.isObject()) {
                throw new IllegalArgumentException();
            }
            return metadata;
        } catch (Exception exception) {
            throw validation("metadataJson must be a JSON object.");
        }
    }

    private RagFeedbackReason parseFeedbackReason(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return RagFeedbackReason.valueOf(value.strip().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw validation("reason must be a supported feedback reason.");
        }
    }

    private String normalizeComment(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String comment = value.strip();
        if (comment.length() > 1_000 || comment.matches("(?is).*\\b(api[_-]?key|authorization|password|secret|token)\\b.*")) {
            throw validation("comment contains unsupported sensitive content or exceeds 1000 characters.");
        }
        return comment;
    }

    private byte[] sha256(String content) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required.", exception);
        }
    }

    private LocalDateTime utcNow() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    private long authorize() {
        long actor = principals.current().filter(principal -> principal.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        try {
            if (!repository.canManageOwnSession(actor)) {
                throw denied();
            }
            return actor;
        } catch (DataAccessException exception) {
            throw permissionUnavailable();
        }
    }

    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED,
                "Current customer assistant session permission is required.");
    }

    private ApiException sessionNotFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Conversation session was not found.");
    }

    private ApiException writeUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant session claim is currently unavailable.");
    }

    private ApiException deleteUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant session delete is currently unavailable.");
    }

    private ApiException listUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant session list is currently unavailable.");
    }

    private ApiException messagesUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant session messages are currently unavailable.");
    }

    private ApiException feedbackUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant feedback is currently unavailable.");
    }

    private ChatSession lockedOwnedSession(String sessionNo, ConversationOwner owner, LocalDateTime now) {
        if (owner.isGuest()) {
            return repository.findOwnedActiveSessionForUpdate(sessionNo, owner, now)
                    .orElseThrow(this::sessionNotFound);
        }
        try {
            long actor = authorize();
            if (owner.userId() == null || actor != owner.userId()) {
                throw denied();
            }
            var found = repository.findOwnedActiveSessionForUpdate(sessionNo, owner, now);
            if (found.isEmpty()) {
                recheck(actor);
                throw sessionNotFound();
            }
            recheck(actor);
            return found.get();
        } catch (DataAccessException | TransactionException exception) {
            throw appendUnavailable();
        }
    }

    private void recheckAfterWrite(ConversationOwner owner) {
        if (owner.isGuest()) {
            return;
        }
        try {
            recheck(owner.userId());
        } catch (DataAccessException | TransactionException exception) {
            throw appendUnavailable();
        }
    }

    private ApiException createUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant session create is currently unavailable.");
    }

    private ApiException appendUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant message append is currently unavailable.");
    }

    private ApiException generationUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant chat generation is currently unavailable.");
    }

    private ApiException streamNotFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Assistant stream was not found.");
    }

    private ApiException streamUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant stream is currently unavailable.");
    }

    private ApiException permissionUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant session permission is currently unavailable.");
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
