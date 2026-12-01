// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 为数据库记录生成分布式唯一主键。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.ChatMessage;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.ChatMessageStatus;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.ChatSenderType;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.ChatSession;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagConversationRepository;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagFeedbackReason;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagMessageFeedback;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagMessageView;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagOwnedAssistantStream;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.ErrorCode;
// 引入主体或安全摘要能力，校验会话归属并避免保存明文凭据。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 为会话、消息和事件生成可公开关联的外部标识。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 JSON 处理能力，编码历史快照并严格检查模型输出结构。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 JSON 处理能力，编码历史快照并严格检查模型输出结构。
import com.fasterxml.jackson.databind.ObjectMapper;
// 固定摘要输入编码，保证跨环境哈希一致。
import java.nio.charset.StandardCharsets;
// 引入主体或安全摘要能力，校验会话归属并避免保存明文凭据。
import java.security.MessageDigest;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.Clock;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.Duration;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.LocalDateTime;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.ZoneOffset;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.List;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import org.springframework.dao.DataAccessException;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.TransactionException;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Isolation;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Propagation;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Transactional;

/** Transactional owner/sequence boundary for RAG conversations. It does not call Chat or Embedding. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 维护会话归属、消息顺序和受保护的状态迁移，不在数据库事务中调用模型。
public class RagConversationService {

    // 会话的持久化有效期为三十天。
    private static final Duration SESSION_TTL = Duration.ofDays(30);
    // 约束单条聊天正文可保存的字符数。
    private static final int MAX_CONTENT_LENGTH = 100_000;
    // 约束可保存元数据的最大字符数。
    private static final int MAX_METADATA_LENGTH = 16_000;
    // 外部会话与消息编号使用的 ULID 字符格式。
    private static final java.util.regex.Pattern SESSION_NO =
            java.util.regex.Pattern.compile("[0-9A-HJKMNP-TV-Z]{26}");

    // 保存当前模块持久化端口。
    private final RagConversationRepository repository;
    // 保存可排序外部标识生成器。
    private final TraceIdGenerator idGenerator;
    // 保存JSON 编解码器。
    private final ObjectMapper objectMapper;
    // 保存可注入的时钟。
    private final Clock clock;
    // 保存当前登录主体提供器。
    private final CurrentPrincipalProvider principals;

    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public RagConversationService(RagConversationRepository repository, TraceIdGenerator idGenerator,
            ObjectMapper objectMapper, Clock clock, CurrentPrincipalProvider principals) {
        // 装配当前模块持久化端口。
        this.repository = repository;
        // 装配可排序外部标识生成器。
        this.idGenerator = idGenerator;
        // 装配JSON 编解码器。
        this.objectMapper = objectMapper;
        // 装配可注入的时钟。
        this.clock = clock;
        // 装配当前登录主体提供器。
        this.principals = principals;
    }

    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 检查归属与现行权限后创建有效期三十天的会话。
    public ChatSession createSession(ConversationOwner owner, String productId, String title) {
        // 要求调用方携带可用的会话归属凭据。
        requireOwner(owner);
        // 读取已校验的可选商品 ID，作为本轮后续校验和返回的依据。
        Long parsedProductId = parseProductId(productId);
        // 读取已使用默认值并校验长度的会话标题，作为本轮后续校验和返回的依据。
        String normalizedTitle = normalizeTitle(title);
        // 读取以 UTC 表示的当前时间，作为本轮后续校验和返回的依据。
        LocalDateTime now = utcNow();
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 生成数据库主键和公开会话号，绑定当前归属、商品范围与三十天有效期。
            return repository.createSession(IdWorker.getId(), idGenerator.next(), owner, parsedProductId,
                    normalizedTitle, now, now.plus(SESSION_TTL));
        }
        try {
            // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
            long actor = authorize();
            // 认证主体必须与会话归属用户相同，缺失或不一致即拒绝。
            if (owner.userId() == null || actor != owner.userId()) {
                // 拒绝当前主体无权管理的会话操作。
                throw denied();
            }
            // 生成数据库主键和公开会话号，绑定当前归属、商品范围与三十天有效期。
            ChatSession created = repository.createSession(IdWorker.getId(), idGenerator.next(), owner,
                    parsedProductId, normalizedTitle, now, now.plus(SESSION_TTL));
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 返回已经落库且再次通过当前权限检查的新会话。
            return created;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw createUnavailable();
        }
    }

    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5, readOnly = true)
    // 按当前归属读取受数量限制的有效会话，登录用户在返回前复核权限。
    public List<ChatSession> listSessions(ConversationOwner owner, int limit) {
        // 要求调用方携带可用的会话归属凭据。
        requireOwner(owner);
        // 会话列表读取数量限制为一至五十项。
        if (limit < 1 || limit > 50) {
            // 以明确字段说明拒绝不合法的用户输入。
            throw validation("limit must be between 1 and 50.");
        }
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 读取当前归属仍有效的会话列表，受调用方数量上限约束。
            return repository.findOwnedActiveSessions(owner, limit);
        }
        try {
            // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
            long actor = authorize();
            // 认证主体必须与会话归属用户相同，缺失或不一致即拒绝。
            if (owner.userId() == null || actor != owner.userId()) {
                // 拒绝当前主体无权管理的会话操作。
                throw denied();
            }
            // 读取当前归属仍有效的会话列表，受调用方数量上限约束。
            List<ChatSession> sessions = repository.findOwnedActiveSessions(owner, limit);
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 返回会话归属与行锁仓储。
            return sessions;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw listUnavailable();
        }
    }

    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5, readOnly = true)
    // 按归属读取会话消息，多取一条供分页判断，并复核登录用户权限。
    public List<RagMessageView> listMessages(String sessionId, ConversationOwner owner, int limit) {
        // 要求调用方携带可用的会话归属凭据。
        requireOwner(owner);
        // 单次消息读取限制为一至一百项，内部额外多取一条用于分页判断。
        if (limit < 1 || limit > 100) {
            // 以明确字段说明拒绝不合法的用户输入。
            throw validation("limit must be between 1 and 100.");
        }
        // 先规范化并验证外部会话号，再用于归属查询。
        String sessionNo = parseSessionNo(sessionId);
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 读取当前归属消息并多取一条，供上层判断是否还有下一页。
            return repository.findOwnedMessages(sessionNo, owner, limit + 1, utcNow());
        }
        try {
            // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
            long actor = authorize();
            // 认证主体必须与会话归属用户相同，缺失或不一致即拒绝。
            if (owner.userId() == null || actor != owner.userId()) {
                // 拒绝当前主体无权管理的会话操作。
                throw denied();
            }
            // 读取当前归属消息并多取一条，供上层判断是否还有下一页。
            List<RagMessageView> messages = repository.findOwnedMessages(sessionNo, owner, limit + 1, utcNow());
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 返回当前归属可见的消息视图。
            return messages;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw messagesUnavailable();
        }
    }

    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5, readOnly = true)
    // 验证流追踪号属于当前有效会话，供事件回放授权使用。
    public RagOwnedAssistantStream findOwnedAssistantStream(String traceId, ConversationOwner owner) {
        // 要求调用方携带可用的会话归属凭据。
        requireOwner(owner);
        // 读取经过格式校验的可选追踪号，作为本轮后续校验和返回的依据。
        String normalizedTraceId = parseTraceId(traceId);
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 按当前归属与有效期查找助手流，供回放授权使用。
            return repository.findOwnedAssistantStream(normalizedTraceId, owner, utcNow())
                    .orElseThrow(this::streamNotFound);
        }
        try {
            // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
            long actor = authorize();
            // 认证主体必须与会话归属用户相同，缺失或不一致即拒绝。
            if (owner.userId() == null || actor != owner.userId()) {
                // 拒绝当前主体无权管理的会话操作。
                throw denied();
            }
            // 按当前归属与有效期查找助手流，供回放授权使用。
            var found = repository.findOwnedAssistantStream(normalizedTraceId, owner, utcNow());
            // 当前归属下未找到有效会话，复核权限后返回不存在错误。
            if (found.isEmpty()) {
                // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
                recheck(actor);
                // 当前归属下流不存在或已失效，不尝试回放其他身份的事件。
                throw streamNotFound();
            }
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 返回已在当前归属与权限校验下查询到的目标。
            return found.get();
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw streamUnavailable();
        }
    }

    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 软删除当前归属会话，并复核登录用户的现行管理权限。
    public void deleteSession(String sessionId, ConversationOwner owner) {
        // 要求调用方携带可用的会话归属凭据。
        requireOwner(owner);
        // 删除前验证外部会话编号格式。
        String sessionNo = parseSessionNo(sessionId);
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 按归属执行会话软删除，未命中时按目标不存在处理。
            if (!repository.softDeleteOwnedSession(sessionNo, owner, utcNow())) {
                // 当前归属下没有有效会话，不暴露其他归属的数据。
                throw sessionNotFound();
            }
            // 该分支已完成本轮处理，立即返回以免继续执行后续路径。
            return;
        }
        try {
            // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
            long actor = authorize();
            // 认证主体必须与会话归属用户相同，缺失或不一致即拒绝。
            if (owner.userId() == null || actor != owner.userId()) {
                // 拒绝当前主体无权管理的会话操作。
                throw denied();
            }
            // 按归属执行会话软删除，未命中时按目标不存在处理。
            if (!repository.softDeleteOwnedSession(sessionNo, owner, utcNow())) {
                // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
                recheck(actor);
                // 当前归属下没有有效会话，不暴露其他归属的数据。
                throw sessionNotFound();
            }
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw deleteUnavailable();
        }
    }

    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 同时验证游客凭据和登录身份，把游客会话归属移交给当前用户。
    public void claimSession(String sessionId, ConversationOwner guestOwner, ConversationOwner userOwner) {
        // 认领会话必须具有原游客归属凭据。
        if (guestOwner == null || !guestOwner.isGuest()) {
            // 将当前校验、权限或依赖失败转换为统一接口错误。
            throw new ApiException(ErrorCode.UNAUTHORIZED, "A valid guest conversation owner is required.");
        }
        // 目标归属必须是有效登录用户，不能把会话移交给另一个游客。
        if (userOwner == null || userOwner.isGuest() || userOwner.userId() == null) {
            // 将当前校验、权限或依赖失败转换为统一接口错误。
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required to claim a conversation.");
        }
        // 认领操作只接受合法外部会话编号。
        String sessionNo = parseSessionNo(sessionId);
        try {
            // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
            long actor = authorize();
            // 当前认证主体必须等于目标用户归属，不接受自报用户身份。
            if (actor != userOwner.userId()) {
                // 拒绝当前主体无权管理的会话操作。
                throw denied();
            }
            // 同时匹配游客归属并迁移为当前登录用户，避免认领其他人的会话。
            if (!repository.claimGuestSession(sessionNo, guestOwner, actor, idGenerator.next(), utcNow())) {
                // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
                recheck(actor);
                // 将当前校验、权限或依赖失败转换为统一接口错误。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Conversation session was not found.");
            }
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw writeUnavailable();
        }
    }

    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 规范化评分、原因和备注后保存当前归属助手消息的反馈。
    public RagMessageFeedback saveFeedback(String messageId, ConversationOwner owner, int rating,
            String reason, String comment) {
        // 要求调用方携带可用的会话归属凭据。
        requireOwner(owner);
        // 读取规范化后的消息编号，作为本轮后续校验和返回的依据。
        String normalizedMessageId = parseMessageNo(messageId);
        // 评分只允许赞同的一或不赞同的负一。
        if (rating != -1 && rating != 1) {
            // 以明确字段说明拒绝不合法的用户输入。
            throw validation("rating must be -1 or 1.");
        }
        // 读取受支持的反馈原因枚举，作为本轮后续校验和返回的依据。
        RagFeedbackReason normalizedReason = parseFeedbackReason(reason);
        // 读取经过长度和敏感词检查的反馈备注，作为本轮后续校验和返回的依据。
        String normalizedComment = normalizeComment(comment);
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 只保存当前归属下目标助手消息的评分、原因和受限备注。
            return repository.saveOwnedFeedback(normalizedMessageId, owner, rating, normalizedReason,
                    normalizedComment, utcNow());
        }
        try {
            // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
            long actor = authorize();
            // 认证主体必须与会话归属用户相同，缺失或不一致即拒绝。
            if (owner.userId() == null || actor != owner.userId()) {
                // 拒绝当前主体无权管理的会话操作。
                throw denied();
            }
            // 声明已持久化的消息反馈，由随后受保护的调用赋值。
            RagMessageFeedback saved;
            try {
                // 只保存当前归属下目标助手消息的评分、原因和受限备注。
                saved = repository.saveOwnedFeedback(normalizedMessageId, owner, rating, normalizedReason,
                        normalizedComment, utcNow());
            // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
            } catch (ApiException exception) {
                // 目标不存在时也再次检查现行权限，避免权限变更被不存在错误掩盖。
                if (exception.errorCode() == ErrorCode.RESOURCE_NOT_FOUND) {
                    // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
                    recheck(actor);
                }
                // 保留原始业务或取消异常，交给上层统一响应与资源清理。
                throw exception;
            }
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 返回已持久化的消息反馈。
            return saved;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw feedbackUnavailable();
        }
    }

    // 在数据库事务内执行本方法，使关联消息与事实写入共同提交或回滚。
    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 锁定当前归属会话，保存内容哈希与有序消息，再复核权限。
    public ChatMessage appendMessage(String sessionId, ConversationOwner owner,
            ChatSenderType senderType, String content, ChatMessageStatus status, String traceId,
            int tokenCount, String metadataJson) {
        // 要求调用方携带可用的会话归属凭据。
        requireOwner(owner);
        // 读取已验证的外部会话编号，作为本轮后续校验和返回的依据。
        String parsedSessionNo = parseSessionNo(sessionId);
        // 发送者类型必填，避免消息失去用户或助手身份。
        if (senderType == null) {
            // 以明确字段说明拒绝不合法的用户输入。
            throw validation("senderType is required.");
        }
        // 读取受长度限制并去首尾空白的消息正文，作为本轮后续校验和返回的依据。
        String normalizedContent = normalizeContent(content);
        // token 数量限制为零到一百万。
        if (tokenCount < 0 || tokenCount > 1_000_000) {
            // 以明确字段说明拒绝不合法的用户输入。
            throw validation("tokenCount must be between 0 and 1000000.");
        }
        // 读取经过格式校验的可选追踪号，作为本轮后续校验和返回的依据。
        String normalizedTraceId = normalizeTraceId(traceId);
        // 读取经过 JSON 对象校验的元数据，作为本轮后续校验和返回的依据。
        String normalizedMetadata = normalizeMetadata(metadataJson);
        // 读取仅用户消息记录的发送者 ID，作为本轮后续校验和返回的依据。
        Long senderUserId = senderType == ChatSenderType.USER && owner.userId() != null
                ? owner.userId() : null;
        // 游客用户消息不绑定任何用户数据库 ID。
        if (senderType == ChatSenderType.USER && owner.isGuest()) {
            // 读取仅用户消息记录的发送者 ID，作为本轮后续校验和返回的依据。
            senderUserId = null;
        }
        // 根据当前是否提供有效值选择调用方状态或默认完成状态，保留缺省或降级语义。
        ChatMessageStatus normalizedStatus = status == null ? ChatMessageStatus.COMPLETED : status;
        // 读取以 UTC 表示的当前时间，作为本轮后续校验和返回的依据。
        LocalDateTime now = utcNow();
        // 读取已授权且有效的会话，作为本轮后续校验和返回的依据。
        ChatSession session = lockedOwnedSession(parsedSessionNo, owner, now);
        // 保存本轮用户消息，分配有序消息身份并固定关联追踪号。
        ChatMessage written = repository.appendMessage(IdWorker.getId(), idGenerator.next(), session, senderType,
                senderUserId, normalizedContent, sha256(normalizedContent), normalizedStatus,
                normalizedTraceId, tokenCount, normalizedMetadata, now);
        // 写入后对登录用户再次确认现行权限，权限失效使事务回滚。
        recheckAfterWrite(owner);
        // 返回刚写入数据库的消息。
        return written;
    }

    /** Creates the empty PENDING assistant row used by the asynchronous stream worker. */
    // 在数据库事务内执行本方法，使关联消息与事实写入共同提交或回滚。
    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 创建空内容 PENDING 助手消息，为异步生成保留持久化身份。
    public ChatMessage appendPendingAssistant(String sessionId, ConversationOwner owner, String traceId) {
        // 未提供历史元数据时使用空值复用待生成消息创建流程。
        return appendPendingAssistant(sessionId, owner, traceId, null);
    }

    // 在数据库事务内执行本方法，使关联消息与事实写入共同提交或回滚。
    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 创建空内容 PENDING 助手消息，为异步生成保留持久化身份。
    public ChatMessage appendPendingAssistant(String sessionId, ConversationOwner owner, String traceId, String metadataJson) {
        // 要求调用方携带可用的会话归属凭据。
        requireOwner(owner);
        // 读取已验证的外部会话编号，作为本轮后续校验和返回的依据。
        String parsedSessionNo = parseSessionNo(sessionId);
        // 读取经过格式校验的可选追踪号，作为本轮后续校验和返回的依据。
        String normalizedTraceId = normalizeTraceId(traceId);
        // 读取以 UTC 表示的当前时间，作为本轮后续校验和返回的依据。
        LocalDateTime now = utcNow();
        // 读取已授权且有效的会话，作为本轮后续校验和返回的依据。
        ChatSession session = lockedOwnedSession(parsedSessionNo, owner, now);
        // 读取可公开引用的消息编号，作为本轮后续校验和返回的依据。
        String messageNo = idGenerator.next();
        // 保存本轮用户消息，分配有序消息身份并固定关联追踪号。
        ChatMessage written = repository.appendMessage(IdWorker.getId(), messageNo, session, ChatSenderType.ASSISTANT,
                null, "", sha256(""), ChatMessageStatus.PENDING, normalizedTraceId, 0, normalizeMetadata(metadataJson), now);
        // 写入后对登录用户再次确认现行权限，权限失效使事务回滚。
        recheckAfterWrite(owner);
        // 返回刚写入数据库的消息。
        return written;
    }

    /**
     * Claims PENDING to STREAMING for ordinary model chat before the worker starts.
     * Guests stay on cookie ownership. Logged-in customers recheck current DB session permission.
     */
    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 在工作线程启动前持久化普通聊天的生成领取，并复核归属权限。
    public ChatMessage claimOrdinaryGeneration(String sessionId, String messageNo, ConversationOwner owner) {
        // 要求调用方携带可用的会话归属凭据。
        requireOwner(owner);
        // 读取已验证的外部会话编号，作为本轮后续校验和返回的依据。
        String parsedSessionNo = parseSessionNo(sessionId);
        // 读取已验证的外部消息编号，作为本轮后续校验和返回的依据。
        String parsedMessageNo = parseMessageNo(messageNo);
        // 读取以 UTC 表示的当前时间，作为本轮后续校验和返回的依据。
        LocalDateTime now = utcNow();
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
            ChatSession session = repository.findOwnedActiveSessionForUpdate(parsedSessionNo, owner, now)
                    .orElseThrow(this::sessionNotFound);
            // 仅尝试领取仍处于 PENDING 的当前助手消息。
            return claimPendingAssistant(session, parsedMessageNo, now);
        }
        try {
            // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
            long actor = authorize();
            // 认证主体必须与会话归属用户相同，缺失或不一致即拒绝。
            if (owner.userId() == null || actor != owner.userId()) {
                // 拒绝当前主体无权管理的会话操作。
                throw denied();
            }
            // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
            var found = repository.findOwnedActiveSessionForUpdate(parsedSessionNo, owner, now);
            // 当前归属下未找到有效会话，复核权限后返回不存在错误。
            if (found.isEmpty()) {
                // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
                recheck(actor);
                // 当前归属下没有有效会话，不暴露其他归属的数据。
                throw sessionNotFound();
            }
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 暂存成功领取生成权后的助手消息，待事务内权限复核后返回。
            ChatMessage claimed;
            try {
                // 仅尝试领取仍处于 PENDING 的当前助手消息。
                claimed = claimPendingAssistant(found.get(), parsedMessageNo, now);
            // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
            } catch (ApiException exception) {
                // 目标不存在时先复核当前主体与权限，再返回该错误。
                if (exception.errorCode() == ErrorCode.RESOURCE_NOT_FOUND) {
                    // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
                    recheck(actor);
                }
                // 保留原始业务或取消异常，交给上层统一响应与资源清理。
                throw exception;
            }
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 返回后台任务或取消路径的唯一处理权标记。
            return claimed;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw generationUnavailable();
        }
    }

    // 仅允许 PENDING 到 STREAMING 的条件更新，已有其他状态时返回现有消息。
    private ChatMessage claimPendingAssistant(ChatSession session, String messageNo, LocalDateTime now) {
        // 读取已落库的助手消息，作为本轮后续校验和返回的依据。
        ChatMessage assistant = repository.findGuideAssistant(session.id(), messageNo)
                .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Assistant message was not found."));
        // 消息已经不处于待生成状态时不再次领取或覆盖现有状态。
        if (assistant.status() != ChatMessageStatus.PENDING) {
            // 返回已落库的助手消息。
            return assistant;
        }
        // 执行带预期状态条件的消息更新，竞争失败时不覆盖其他终态。
        if (!repository.transitionMessage(messageNo, ChatMessageStatus.PENDING, ChatMessageStatus.STREAMING,
                "", sha256(""), 0, null, now)) {
            // 将当前校验、权限或依赖失败转换为统一接口错误；将当前版本或生成权已变化的情况作为状态冲突处理。
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "Assistant message state changed before the worker update.");
        }
        // 返回已落库的助手消息。
        return assistant;
    }

    /** Performs a guarded state transition for a worker-owned assistant message. */
    // 在数据库事务内执行本方法，使关联消息与事实写入共同提交或回滚。
    @Transactional
    // 按预期状态更新助手消息，拒绝竞争失败或非法的内容与 token 数。
    public void transitionAssistantMessage(String messageNo, ChatMessageStatus expectedStatus,
            ChatMessageStatus nextStatus, String content, int tokenCount, String metadataJson) {
        // 读取已验证的外部消息编号，作为本轮后续校验和返回的依据。
        String parsedMessageNo = parseMessageNo(messageNo);
        // 预期状态、目标状态和正文不可缺失，正文与 token 数均需在允许范围内。
        if (expectedStatus == null || nextStatus == null || content == null
                || content.length() > MAX_CONTENT_LENGTH || tokenCount < 0 || tokenCount > 1_000_000) {
            // 以明确字段说明拒绝不合法的用户输入。
            throw validation("assistant message transition is invalid.");
        }
        // 读取经过 JSON 对象校验的元数据，作为本轮后续校验和返回的依据。
        String normalizedMetadata = normalizeMetadata(metadataJson);
        // 执行带预期状态条件的消息更新，竞争失败时不覆盖其他终态。
        if (!repository.transitionMessage(parsedMessageNo, expectedStatus, nextStatus, content,
                sha256(content), tokenCount, normalizedMetadata, utcNow())) {
            // 将当前校验、权限或依赖失败转换为统一接口错误；将当前版本或生成权已变化的情况作为状态冲突处理。
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "Assistant message state changed before the worker update.");
        }
    }

    // 拒绝缺少会话归属凭据的调用。
    private void requireOwner(ConversationOwner owner) {
        // 缺少归属对象时无法进行任何会话或消息操作。
        if (owner == null) {
            // 以明确字段说明拒绝不合法的用户输入。
            throw validation("conversation owner is required.");
        }
    }

    // 允许无商品范围；指定商品时验证正整数 ID。
    private Long parseProductId(String value) {
        // 此字段允许缺省，空值或纯空白沿可选字段分支处理。
        if (value == null || value.isBlank()) {
            // 返回空值表达该可选字段不存在或该识别路径未命中。
            return null;
        }
        // 复用正整数 ID 解析，给错误保留具体字段名称。
        return parseId(value, "productId");
    }

    // 解析可空的正整数定位 ID，越界或格式错误时返回空值。
    private long parseId(String value, String field) {
        try {
            // 按无符号 long 解析输入，随后仍要求结果在支持的正数范围内。
            long id = Long.parseUnsignedLong(value == null ? "" : value.trim());
            // 无符号解析结果仍必须在支持的正数范围内。
            if (id <= 0) {
                // 让非正数与格式或溢出错误统一走字段校验异常。
                throw new NumberFormatException();
            }
            // 返回通过正数范围校验的数据库 ID。
            return id;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (NumberFormatException exception) {
            // 以明确字段说明拒绝不合法的用户输入。
            throw validation(field + " must be a positive integer within the supported ID range.");
        }
    }

    // 规范化并验证外部会话编号，拒绝不符合 ULID 字符格式的值。
    private String parseSessionNo(String value) {
        // 去首尾空白并转为根区域大写，统一外部编号比较方式。
        String sessionNo = value == null ? "" : value.strip().toUpperCase(java.util.Locale.ROOT);
        // 会话外部编号须满足固定 ULID 字符格式。
        if (!SESSION_NO.matcher(sessionNo).matches()) {
            // 以明确字段说明拒绝不合法的用户输入。
            throw validation("sessionId must be a valid session identifier.");
        }
        // 返回已验证的规范化会话号。
        return sessionNo;
    }

    // 规范化并验证外部消息编号。
    private String parseMessageNo(String value) {
        // 根据当前是否提供有效值选择可公开引用的消息编号，保留缺省或降级语义。
        String messageNo = value == null ? "" : value.strip().toUpperCase(java.util.Locale.ROOT);
        // 消息外部编号与会话号采用相同的 ULID 字符约束。
        if (!SESSION_NO.matcher(messageNo).matches()) {
            // 以明确字段说明拒绝不合法的用户输入。
            throw validation("messageId must be a valid message identifier.");
        }
        // 返回可公开引用的消息编号。
        return messageNo;
    }

    // 为空标题使用默认文本，并限制可保存标题长度。
    private String normalizeTitle(String value) {
        // 未提供标题时使用 New session，其他标题去首尾空白。
        String title = value == null || value.isBlank() ? "New session" : value.strip();
        // 最终标题长度必须在一到二百五十五字符之间。
        if (title.isEmpty() || title.length() > 255) {
            // 以明确字段说明拒绝不合法的用户输入。
            throw validation("title must contain 1 to 255 characters.");
        }
        // 返回可直接保存的规范化标题。
        return title;
    }

    // 拒绝空白或超长消息，统一去除首尾空白。
    private String normalizeContent(String value) {
        // 用户正文必须非空白且去空白后长度不超过十万字符。
        if (value == null || value.isBlank() || value.strip().length() > MAX_CONTENT_LENGTH) {
            // 以明确字段说明拒绝不合法的用户输入。
            throw validation("content must contain 1 to 100000 characters.");
        }
        // 保留正文内部格式，只移除首尾空白。
        return value.strip();
    }

    // 允许缺少追踪号；有值时去空白并验证 ULID 格式。
    private String normalizeTraceId(String value) {
        // 此字段允许缺省，空值或纯空白沿可选字段分支处理。
        if (value == null || value.isBlank()) {
            // 返回空值表达该可选字段不存在或该识别路径未命中。
            return null;
        }
        // 读取贯穿消息、事件和追踪的关联号，作为本轮后续校验和返回的依据。
        String traceId = value.strip();
        // 可选追踪号一旦提供，就必须满足外部 ULID 字符格式。
        if (!traceId.matches("[0-9A-HJKMNP-TV-Z]{26}")) {
            // 以明确字段说明拒绝不合法的用户输入。
            throw validation("traceId must be a valid ULID.");
        }
        // 返回贯穿消息、事件和追踪的关联号。
        return traceId;
    }

    // 规范化并验证必须提供的追踪号。
    private String parseTraceId(String value) {
        // 根据当前是否提供有效值选择贯穿消息、事件和追踪的关联号，保留缺省或降级语义。
        String traceId = value == null ? "" : value.strip().toUpperCase(java.util.Locale.ROOT);
        // 必填追踪号规范化后必须符合外部 ULID 字符格式。
        if (!traceId.matches("[0-9A-HJKMNP-TV-Z]{26}")) {
            // 以明确字段说明拒绝不合法的用户输入。
            throw validation("traceId must be a valid ULID.");
        }
        // 返回贯穿消息、事件和追踪的关联号。
        return traceId;
    }

    // 只接收有界 JSON 对象元数据，拒绝数组或无法解析内容。
    private String normalizeMetadata(String value) {
        // 此字段允许缺省，空值或纯空白沿可选字段分支处理。
        if (value == null || value.isBlank()) {
            // 返回空值表达该可选字段不存在或该识别路径未命中。
            return null;
        }
        // 读取需要保存的导购轮次历史元数据，作为本轮后续校验和返回的依据。
        String metadata = value.strip();
        // 历史元数据不能超过一万六千字符。
        if (metadata.length() > MAX_METADATA_LENGTH) {
            // 以明确字段说明拒绝不合法的用户输入。
            throw validation("metadataJson must not exceed 16000 characters.");
        }
        try {
            // 解析 JSON 结构，并由后续字段检查拒绝不符合契约的内容。
            JsonNode node = objectMapper.readTree(metadata);
            // 解析结果必须是 JSON 对象，拒绝空节点和数组等其他类型。
            if (node == null || !node.isObject()) {
                // 拒绝不符合该业务对象或参数契约的输入。
                throw new IllegalArgumentException();
            }
            // 返回需要保存的导购轮次历史元数据。
            return metadata;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (Exception exception) {
            // 以明确字段说明拒绝不合法的用户输入。
            throw validation("metadataJson must be a JSON object.");
        }
    }

    // 把可空反馈原因映射为受支持枚举。
    private RagFeedbackReason parseFeedbackReason(String value) {
        // 此字段允许缺省，空值或纯空白沿可选字段分支处理。
        if (value == null || value.isBlank()) {
            // 返回空值表达该可选字段不存在或该识别路径未命中。
            return null;
        }
        try {
            // 把规范化后的可选原因转换为受支持的反馈枚举。
            return RagFeedbackReason.valueOf(value.strip().toUpperCase(java.util.Locale.ROOT));
        // 将无效结构或参数视为不可靠输出，停止继续使用该结果。
        } catch (IllegalArgumentException exception) {
            // 以明确字段说明拒绝不合法的用户输入。
            throw validation("reason must be a supported feedback reason.");
        }
    }

    // 限制反馈备注长度，并拦截疑似凭据关键词。
    private String normalizeComment(String value) {
        // 此字段允许缺省，空值或纯空白沿可选字段分支处理。
        if (value == null || value.isBlank()) {
            // 返回空值表达该可选字段不存在或该识别路径未命中。
            return null;
        }
        // 反馈备注去首尾空白，内部文本保持原样。
        String comment = value.strip();
        // 备注超过一千字符或含疑似 API 密钥、密码等关键词时拒绝保存。
        if (comment.length() > 1_000 || comment.matches("(?is).*\\b(api[_-]?key|authorization|password|secret|token)\\b.*")) {
            // 以明确字段说明拒绝不合法的用户输入。
            throw validation("comment contains unsupported sensitive content or exceeds 1000 characters.");
        }
        // 返回经过长度与敏感内容检查的备注。
        return comment;
    }

    // 使用确定字符编码计算 SHA-256 摘要，供身份、内容或追踪校验使用。
    private byte[] sha256(String content) {
        try {
            // 对确定编码计算 SHA-256，用于内容身份或幂等一致性检查。
            return MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (java.security.NoSuchAlgorithmException exception) {
            // 报告系统依赖或内部事实不完整，阻止输出伪成功结果。
            throw new IllegalStateException("SHA-256 is required.", exception);
        }
    }

    // 从注入时钟获取数据库使用的 UTC 时间。
    private LocalDateTime utcNow() {
        // 统一以 UTC 时间写入数据库事实，避免服务器时区影响。
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    // 读取当前登录主体并查询其现行会话管理权限，依赖失败时拒绝访问。
    private long authorize() {
        // 从当前认证上下文取得登录主体，不接受请求中自报的用户 ID。
        long actor = principals.current().filter(principal -> principal.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        try {
            // 根据数据库中的现行权限判断当前主体是否还能管理自己的助手会话。
            if (!repository.canManageOwnSession(actor)) {
                // 拒绝当前主体无权管理的会话操作。
                throw denied();
            }
            // 返回从当前认证主体读取的用户 ID。
            return actor;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw permissionUnavailable();
        }
    }

    // 重新确认当前主体与权限，避免操作期间的权限变化被忽略。
    private void recheck(long actor) {
        // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
        if (authorize() != actor) {
            // 拒绝当前主体无权管理的会话操作。
            throw denied();
        }
    }

    // 创建当前用户缺少助手会话管理权限的拒绝错误。
    private ApiException denied() {
        // 构建权限不足的明确接口错误，不暴露其他会话事实。
        return new ApiException(ErrorCode.ACCESS_DENIED,
                "Current customer assistant session permission is required.");
    }

    // 创建当前归属下会话不存在或已失效的错误。
    private ApiException sessionNotFound() {
        // 构建当前归属下目标不存在或已过期的明确错误。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Conversation session was not found.");
    }

    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException writeUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant session claim is currently unavailable.");
    }

    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException deleteUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant session delete is currently unavailable.");
    }

    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException listUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant session list is currently unavailable.");
    }

    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException messagesUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant session messages are currently unavailable.");
    }

    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException feedbackUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant feedback is currently unavailable.");
    }

    // 在现行权限与归属校验后锁定有效会话，作为消息写入的共同边界。
    private ChatSession lockedOwnedSession(String sessionNo, ConversationOwner owner, LocalDateTime now) {
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
            return repository.findOwnedActiveSessionForUpdate(sessionNo, owner, now)
                    .orElseThrow(this::sessionNotFound);
        }
        try {
            // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
            long actor = authorize();
            // 认证主体必须与会话归属用户相同，缺失或不一致即拒绝。
            if (owner.userId() == null || actor != owner.userId()) {
                // 拒绝当前主体无权管理的会话操作。
                throw denied();
            }
            // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
            var found = repository.findOwnedActiveSessionForUpdate(sessionNo, owner, now);
            // 当前归属下未找到有效会话，复核权限后返回不存在错误。
            if (found.isEmpty()) {
                // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
                recheck(actor);
                // 当前归属下没有有效会话，不暴露其他归属的数据。
                throw sessionNotFound();
            }
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 返回已在当前归属与权限校验下查询到的目标。
            return found.get();
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw appendUnavailable();
        }
    }

    // 游客依赖原有归属校验；登录用户在写入后再次查询权限。
    private void recheckAfterWrite(ConversationOwner owner) {
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 该分支已完成本轮处理，立即返回以免继续执行后续路径。
            return;
        }
        try {
            // 以当前归属的用户身份重新验证会话管理权限。
            recheck(owner.userId());
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw appendUnavailable();
        }
    }

    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException createUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant session create is currently unavailable.");
    }

    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException appendUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant message append is currently unavailable.");
    }

    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException generationUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant chat generation is currently unavailable.");
    }

    // 构建当前归属下助手流不存在的错误。
    private ApiException streamNotFound() {
        // 构建当前归属下目标不存在或已过期的明确错误。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Assistant stream was not found.");
    }

    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException streamUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant stream is currently unavailable.");
    }

    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException permissionUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Assistant session permission is currently unavailable.");
    }

    // 创建参数校验错误，保留具体字段说明。
    private ApiException validation(String message) {
        // 把具体参数原因封装为统一校验错误。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
