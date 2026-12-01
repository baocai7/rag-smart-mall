package com.example.smartmall.rag.domain;

// 引入 LocalDateTime，提供时间、集合、数值或传输等基础类型。
import java.time.LocalDateTime;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;
// 引入 Optional，提供时间、集合、数值或传输等基础类型。
import java.util.Optional;

// 会话、消息和反馈的持久化端口；所有者条件与消息状态转换是业务隔离边界。
public interface RagConversationRepository {

    // 读取当前数据库授权，确认指定用户仍能管理自己的会话。
    boolean canManageOwnSession(long actorId);

    // 保存新会话、所有者、关联商品、标题及有效期限。
    ChatSession createSession(long id, String sessionNo, ConversationOwner owner, Long productId,
            // 展示标题；会话或提交有效截止时间。
            String title, LocalDateTime now, LocalDateTime expiresAt);

    // 在事务内锁定当前所有者仍有效的会话，支持数据库 ID 或公开会话号查找。
    Optional<ChatSession> findOwnedActiveSessionForUpdate(long sessionId, ConversationOwner owner,
            LocalDateTime now);

    // 在事务内锁定当前所有者仍有效的会话，支持数据库 ID 或公开会话号查找。
    Optional<ChatSession> findOwnedActiveSessionForUpdate(String sessionNo, ConversationOwner owner,
            LocalDateTime now);

    // 仅列出该所有者的有效会话，按 limit 限制数量。
    List<ChatSession> findOwnedActiveSessions(ConversationOwner owner, int limit);

    // 对匹配所有者的会话做软删除，并返回是否成功。
    boolean softDeleteOwnedSession(String sessionNo, ConversationOwner owner, LocalDateTime now);

    // 将访客会话转交给指定登录用户，同时写入追踪与审计时间。
    boolean claimGuestSession(String sessionNo, ConversationOwner guestOwner, long userId,
            // 本次请求追踪号，用于关联流事件和审计。
            String traceId, LocalDateTime now);

    // 读取所有者可访问的会话消息及引用，限制结果数量。
    List<RagMessageView> findOwnedMessages(String sessionNo, ConversationOwner owner, int limit,
            LocalDateTime now);

    // 按 traceId 查询当前所有者可重连的助手流数据库身份。
    Optional<RagOwnedAssistantStream> findOwnedAssistantStream(String traceId,
            ConversationOwner owner, LocalDateTime now);

    /** Only under the already acquired current session ownership lock. */
    // 在已经取得会话锁的前提下读取指定导购助手消息。
    Optional<ChatMessage> findGuideAssistant(long sessionId, String messageNo);

    // 为当前所有者可见的消息保存评分、原因及评论。
    RagMessageFeedback saveOwnedFeedback(String messageNo, ConversationOwner owner, int rating,
            // 受控业务原因代码；用户提交的补充反馈文本。
            RagFeedbackReason reason, String comment, LocalDateTime now);

    // 在会话中追加消息并保存正文摘要、状态、Token 用量与元数据。
    ChatMessage appendMessage(long messageId, String messageNo, ChatSession session,
            // 发送者类型，区分用户、助手、客服与系统；发送消息的用户 ID，非用户消息允许为空；消息或提示词正文，供对应业务读取；内容摘要，用于追踪正文版本。
            ChatSenderType senderType, Long senderUserId, String content, byte[] contentHash,
            // 该记录当前业务状态，状态流转由服务层约束；本次请求追踪号，用于关联流事件和审计；消息记录的 Token 用量；结构化业务元数据，不能视作公开原文直接输出。
            ChatMessageStatus status, String traceId, int tokenCount, String metadataJson,
            LocalDateTime now);

    /** Advances one generated assistant message without exposing an arbitrary message update API. */
    // 只有当前状态等于 expectedStatus 才推进生成消息，避免覆盖并发终态。
    boolean transitionMessage(String messageNo, ChatMessageStatus expectedStatus,
            // 消息或提示词正文，供对应业务读取；内容摘要，用于追踪正文版本；消息记录的 Token 用量。
            ChatMessageStatus nextStatus, String content, byte[] contentHash, int tokenCount,
            // 结构化业务元数据，不能视作公开原文直接输出。
            String metadataJson, LocalDateTime now);

    /** Fails abandoned assistant work after the configured stream deadline and recovery grace. */
    // 批量将超过截止时间的助手工作标为失败，返回恢复处理条数。
    int failStaleAssistantMessages(LocalDateTime createdBefore, int limit, String content,
            // 内容摘要，用于追踪正文版本；结构化业务元数据，不能视作公开原文直接输出。
            byte[] contentHash, String metadataJson);
}
