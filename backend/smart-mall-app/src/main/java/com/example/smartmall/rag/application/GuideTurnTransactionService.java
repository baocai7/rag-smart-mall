// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 为数据库记录生成分布式唯一主键。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.*;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.*;
// 引入主体或安全摘要能力，校验会话归属并避免保存明文凭据。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 为会话、消息和事件生成可公开关联的外部标识。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 JSON 处理能力，编码历史快照并严格检查模型输出结构。
import com.fasterxml.jackson.databind.ObjectMapper;
// 固定摘要输入编码，保证跨环境哈希一致。
import java.nio.charset.StandardCharsets;
// 引入主体或安全摘要能力，校验会话归属并避免保存明文凭据。
import java.security.MessageDigest;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.*;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.*;
// 引入后台执行与调度能力，限制任务期限并处理线程取消。
import java.util.concurrent.CancellationException;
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

/** Internal admission only: never starts generation and never accepts client-supplied slots/rounds. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 在短事务内提交导购轮次与消息，幂等领取生成权，并在生成及完成前校验当前状态。
public class GuideTurnTransactionService {
    // 保存会话归属与行锁仓储。
    private final RagConversationRepository sessions;
    // 保存会话及消息持久化边界。
    private final RagConversationService conversations;
    // 保存导购轮次提交仓储。
    private final GuideTurnCommitRepository commits;
    // 保存短期导购状态存储。
    private final GuideStateStore states;
    // 保存已提交导购意图的投影协调器。
    private final GuideTurnProjectionService projections;
    // 保存本服务的受限运行配置。
    private final GuideStateProperties properties;
    // 保存JSON 编解码器。
    private final ObjectMapper mapper;
    // 保存可排序外部标识生成器。
    private final TraceIdGenerator ids;
    // 保存可注入的时钟。
    private final Clock clock;
    // 保存当前登录主体提供器。
    private final CurrentPrincipalProvider principals;
    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public GuideTurnTransactionService(RagConversationRepository sessions,RagConversationService conversations,
            GuideTurnCommitRepository commits,GuideStateStore states,GuideTurnProjectionService projections,
            GuideStateProperties properties,ObjectMapper mapper,TraceIdGenerator ids,Clock clock,
            CurrentPrincipalProvider principals) {
        // 装配会话归属与行锁仓储、会话及消息持久化边界、导购轮次提交仓储、短期导购状态存储。
        this.sessions=sessions;this.conversations=conversations;this.commits=commits;this.states=states;
        // 装配已提交导购意图的投影协调器、本服务的受限运行配置、JSON 编解码器、可排序外部标识生成器、可注入的时钟。
        this.projections=projections;this.properties=properties;this.mapper=mapper;this.ids=ids;this.clock=clock;
        // 装配当前登录主体提供器。
        this.principals=principals;
    }
    // REQUIRES_NEW ensures even an internal caller cannot roll back the SQL intent after projection.
    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation=Propagation.REQUIRES_NEW, isolation=Isolation.READ_COMMITTED, timeout=10)
    // 独立提交导购轮次准入意图，供随后状态投影使用。
    public GuideTurnCommit prepare(String sessionNo,ConversationOwner owner,String requestId,String revision,String message) {
        // 内部状态准入不带商品和额外约束，复用同一幂等提交入口。
        return prepareInput(sessionNo,owner,requestId,revision,message,null,null);
    }
    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation=Propagation.REQUIRES_NEW, isolation=Isolation.READ_COMMITTED, timeout=10)
    // 校验商品与约束范围，把聊天请求范围一并纳入导购幂等准入。
    public GuideTurnCommit prepareChat(String sessionNo,ConversationOwner owner,String requestId,String revision,
            String message,String productId,String constraints) {
        // 校验导购聊天可接受的商品编号格式与约束长度。
        if (productId!=null && !productId.matches("[1-9][0-9]{0,19}") || constraints!=null && constraints.length()>2000) {
            // 将当前校验、权限或依赖失败转换为统一接口错误。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid guide chat scope.");
        }
        // 将聊天范围一并传递到幂等哈希与提交校验。
        return prepareInput(sessionNo,owner,requestId,revision,message,productId,constraints);
    }
    // 复核归属和权限，在会话行锁保护下提交导购消息与下一轮快照。
    private GuideTurnCommit prepareInput(String sessionNo,ConversationOwner owner,String requestId,String revision,
            String message,String productId,String constraints) {
        // 缺少归属证明时立即拒绝，禁止无身份会话读写。
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
        // 要求请求 ID 和版本均为 UUID，且消息非空、未超过四千字符。
        if (!GuideProposal.uuid(requestId) || !GuideProposal.uuid(revision) || message==null || message.isBlank() || message.length()>4000) {
            // 将当前校验、权限或依赖失败转换为统一接口错误。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid guide turn request.");
        }
        // 读取规范化后的会话外部编号，作为本轮后续校验和返回的依据。
        String no = parseSessionNo(sessionNo);
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 游客通过会话归属锁直接准入，不套用登录用户的权限查询。
            return admit(ownedSession(no,owner),owner,requestId,revision,message,productId,constraints);
        }
        // 声明从当前认证主体读取的用户 ID，由随后受保护的调用赋值。
        long actor;
        // 声明已授权且有效的会话，由随后受保护的调用赋值。
        ChatSession session;
        try {
            // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
            actor = authorize();
            // 认证主体必须与会话归属用户相同，缺失或不一致即拒绝。
            if (owner.userId() == null || actor != owner.userId()) throw denied();
            // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
            var found = sessions.findOwnedActiveSessionForUpdate(no,owner,now());
            // 当前归属下未找到有效会话，复核权限后返回不存在错误。
            if (found.isEmpty()) {
                // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
                recheck(actor);
                // 当前归属下没有有效会话，不暴露其他归属的数据。
                throw sessionNotFound();
            }
            // 读取已授权且有效的会话；当前分支已确认目标存在。
            session = found.get();
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 先协调已提交但尚未投影的导购意图，使后续读写基于最新状态。
            projections.reconcile(session,owner);
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw prepareUnavailable();
        }
        // 读取导购消息及下一轮偏好的持久化意图，作为本轮后续校验和返回的依据。
        GuideTurnCommit commit = admit(session,owner,requestId,revision,message,productId,constraints);
        try {
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw prepareUnavailable();
        }
        // 返回导购消息及下一轮偏好的持久化意图。
        return commit;
    }
    // 按请求 ID 与输入哈希实现幂等，创建用户消息、待生成助手消息及轮次提交记录。
    private GuideTurnCommit admit(ChatSession session,ConversationOwner owner,String requestId,String revision,
            String message,String productId,String constraints) {
        // 读取当前提交输入的 SHA-256 哈希，作为本轮后续校验和返回的依据。
        String hash=hash(revision,message,productId,constraints);
        // 按会话、归属哈希和请求 ID 查找已提交轮次，支撑幂等处理。
        var existing=commits.find(session.id(),GuideTurnCommit.ownerHash(owner),requestId);
        // 同一会话、归属和请求 ID 已提交时进入幂等重试路径。
        if (existing.isPresent()) {
            // 当前请求版本、幂等输入或目录事实不再匹配，要求重读或重建预览。
            if (!hash.equals(existing.get().requestHash())) throw conflict("Guide request ID was already used with different input.");
            // 输入哈希一致时返回原提交，不重复创建消息或增加轮次。
            return existing.get();
        }
        // 读取当前归属的短期导购状态，供版本及快照核对。
        var current=states.read(session.id(),owner);
        // 请求或提案版本必须与当前待操作状态相同，否则要求重新读取或预览。
        if (!revision.equals(current.revision())) throw conflict("Guide state changed; read the current revision.");
        // 当前请求版本、幂等输入或目录事实不再匹配，要求重读或重建预览。
        if (current.guideRound()>=properties.maxRounds()) throw conflict("Guide round limit reached; reset is required.");
        // 为下一轮生成新版本号，保留已确认偏好并推进轮次。
        var next=new GuideStateSnapshot(UUID.randomUUID().toString(),current.guideRound()+1,current.guideSlots(),true);
        // 读取需要保存的导购轮次历史元数据，作为本轮后续校验和返回的依据。
        String metadata=encode(Map.of("guideTurnId",requestId,"guideSlots",next.guideSlots(),"guideRound",next.guideRound(),"guideRevision",next.revision()));
        // 读取贯穿消息、事件和追踪的关联号，作为本轮后续校验和返回的依据。
        String traceId=ids.next();
        // 保存本轮用户消息，分配有序消息身份并固定关联追踪号。
        var user=conversations.appendMessage(session.sessionNo(),owner,ChatSenderType.USER,message,
                ChatMessageStatus.COMPLETED,traceId,0,metadata);
        // 读取已落库的助手消息，作为本轮后续校验和返回的依据。
        var assistant=conversations.appendPendingAssistant(session.sessionNo(),owner,traceId,metadata);
        // 读取以 UTC 表示的当前时间，作为本轮后续校验和返回的依据。
        var now=now();var expiry=now.plus(properties.stateTtl());
        // 提交意图不能比其所属会话存活更久。
        if (session.expiresAt()!=null && session.expiresAt().isBefore(expiry)) expiry=session.expiresAt();
        // 固定本轮请求哈希、状态快照及两条消息身份，初始等待投影。
        var commit=new GuideTurnCommit(IdWorker.getId(),session.id(),requestId,hash,revision,next,
                user.messageNo(),assistant.messageNo(),GuideTurnCommit.ProjectionStatus.PENDING,expiry);
        // 把轮次意图与消息身份持久化，供后续 Redis 投影和重试恢复。
        commits.insert(commit,GuideTurnCommit.ownerHash(owner),now);
        // 返回导购消息及下一轮偏好的持久化意图。
        return commit;
    }
    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation=Propagation.REQUIRES_NEW, isolation=Isolation.READ_COMMITTED, timeout=10)
    // 协调已提交导购意图到 Redis，并返回该请求的投影状态。
    public GuideTurnCommit project(String sessionNo,ConversationOwner owner,String requestId) {
        // 缺少归属证明时立即拒绝，禁止无身份会话读写。
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
        // 将当前校验、权限或依赖失败转换为统一接口错误。
        if (!GuideProposal.uuid(requestId)) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid guide request ID.");
        // 读取规范化后的会话外部编号，作为本轮后续校验和返回的依据。
        String no=parseSessionNo(sessionNo);
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 游客仍需锁定归属会话后才协调投影。
            return finish(ownedSession(no,owner),owner,requestId);
        }
        // 声明从当前认证主体读取的用户 ID，由随后受保护的调用赋值。
        long actor;
        // 声明已授权且有效的会话，由随后受保护的调用赋值。
        ChatSession session;
        try {
            // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
            actor=authorize();
            // 认证主体必须与会话归属用户相同，缺失或不一致即拒绝。
            if (owner.userId()==null || actor!=owner.userId()) throw denied();
            // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
            var found=sessions.findOwnedActiveSessionForUpdate(no,owner,now());
            // 当前归属下未找到有效会话，复核权限后返回不存在错误。
            if (found.isEmpty()) {
                // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
                recheck(actor);
                // 当前归属下没有有效会话，不暴露其他归属的数据。
                throw sessionNotFound();
            }
            // 读取已授权且有效的会话；当前分支已确认目标存在。
            session=found.get();
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw projectUnavailable();
        }
        // 读取导购消息及下一轮偏好的持久化意图，作为本轮后续校验和返回的依据。
        GuideTurnCommit commit=finish(session,owner,requestId);
        try {
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw projectUnavailable();
        }
        // 返回导购消息及下一轮偏好的持久化意图。
        return commit;
    }
    // 协调该会话待投影记录，再读取本次请求的持久化提交结果。
    private GuideTurnCommit finish(ChatSession session,ConversationOwner owner,String requestId) {
        // 先协调已提交但尚未投影的导购意图，使后续读写基于最新状态。
        projections.reconcile(session,owner);
        // 按会话、归属哈希和请求 ID 查找已提交轮次，支撑幂等处理。
        return commits.find(session.id(),GuideTurnCommit.ownerHash(owner),requestId)
                .orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Guide turn was not found."));
    }

    /** STREAMING is a durable, non-reclaimable generation claim, committed before queueing/provider access. */
    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation=Propagation.REQUIRES_NEW, isolation=Isolation.READ_COMMITTED, timeout=10)
    // 把待生成消息持久化迁移为生成中；只有首次成功领取才允许启动工作线程。
    public GenerationStart claimGeneration(String sessionNo,ConversationOwner owner,String requestId) {
        // 缺少归属证明时立即拒绝，禁止无身份会话读写。
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
        // 将当前校验、权限或依赖失败转换为统一接口错误。
        if (!GuideProposal.uuid(requestId)) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid guide request ID.");
        // 读取规范化后的会话外部编号，作为本轮后续校验和返回的依据。
        String no=parseSessionNo(sessionNo);
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 游客在有效归属行锁内领取本轮生成权。
            return claim(ownedSession(no,owner),owner,requestId);
        }
        // 声明从当前认证主体读取的用户 ID，由随后受保护的调用赋值。
        long actor;
        // 声明已授权且有效的会话，由随后受保护的调用赋值。
        ChatSession session;
        try {
            // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
            actor=authorize();
            // 认证主体必须与会话归属用户相同，缺失或不一致即拒绝。
            if (owner.userId()==null || actor!=owner.userId()) throw denied();
            // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
            var found=sessions.findOwnedActiveSessionForUpdate(no,owner,now());
            // 当前归属下未找到有效会话，复核权限后返回不存在错误。
            if (found.isEmpty()) {
                // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
                recheck(actor);
                // 当前归属下没有有效会话，不暴露其他归属的数据。
                throw sessionNotFound();
            }
            // 读取已授权且有效的会话；当前分支已确认目标存在。
            session=found.get();
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 先协调已提交但尚未投影的导购意图，使后续读写基于最新状态。
            projections.reconcile(session,owner);
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw claimUnavailable();
        }
        // 读取本轮生成权领取结果，作为本轮后续校验和返回的依据。
        GenerationStart start=claim(session,owner,requestId);
        try {
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw claimUnavailable();
        }
        // 返回本轮生成权领取结果。
        return start;
    }
    // 检查提交仍对应当前状态，再将助手消息从 PENDING 转为 STREAMING。
    private GenerationStart claim(ChatSession session,ConversationOwner owner,String requestId) {
        // 按会话、归属哈希和请求 ID 查找已提交轮次，支撑幂等处理。
        var commit=commits.find(session.id(),GuideTurnCommit.ownerHash(owner),requestId)
                .orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Guide turn was not found."));
        // 读取已落库的助手消息，作为本轮后续校验和返回的依据。
        var assistant=sessions.findGuideAssistant(session.id(),commit.assistantMessageNo())
                .orElseThrow(()->conflict("Guide assistant message was not found."));
        // 已有非待生成状态说明本次未赢得首次领取，返回消息供回放。
        if (assistant.status()!=ChatMessageStatus.PENDING) return new GenerationStart(assistant,false);
        // 当前请求版本、幂等输入或目录事实不再匹配，要求重读或重建预览。
        if (!current(commit,owner)) throw conflict("Guide turn no longer matches the current state.");
        // 按预期状态迁移助手消息，避免并发终态相互覆盖。
        conversations.transitionAssistantMessage(assistant.messageNo(),ChatMessageStatus.PENDING,ChatMessageStatus.STREAMING,"",0,null);
        // 成功将消息迁移为生成中，本次调用拥有唯一启动权。
        return new GenerationStart(assistant,true);
    }
    /** Used immediately before generation and again inside the atomic answer completion transaction. */
    // 在数据库事务内执行本方法，使关联消息与事实写入共同提交或回滚。
    @Transactional
    // 在会话行锁内检查归属、轮次提交、当前偏好和消息生成状态。
    public void checkGeneration(ChatMessage assistant,ConversationOwner owner,String requestId) {
        // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
        var session=sessions.findOwnedActiveSessionForUpdate(assistant.sessionId(),owner,now())
                .orElseThrow(()->new CancellationException("Guide conversation ownership changed."));
        // 先协调已提交但尚未投影的导购意图，使后续读写基于最新状态。
        projections.reconcile(session,owner);
        // 按会话、归属哈希和请求 ID 查找已提交轮次，支撑幂等处理。
        var commit=commits.find(session.id(),GuideTurnCommit.ownerHash(owner),requestId)
                .orElseThrow(()->new CancellationException("Guide turn ownership changed."));
        // 助手身份、提交快照、当前偏好和持久化消息状态必须仍一致。
        if (!commit.assistantMessageNo().equals(assistant.messageNo()) || !current(commit,owner)
                || sessions.findGuideAssistant(session.id(),assistant.messageNo()).map(ChatMessage::status)
                        .orElse(null)!=ChatMessageStatus.STREAMING) throw new CancellationException("Guide turn state changed.");
    }
    // 在数据库事务内执行本方法，使关联消息与事实写入共同提交或回滚。
    @Transactional
    // 通过生成有效性检查后读取该轮已提交快照。
    public GuideStateSnapshot generatingSnapshot(ChatMessage assistant,ConversationOwner owner,String requestId) {
        // 先检查归属、轮次、版本和消息状态，再允许读取本轮快照。
        checkGeneration(assistant,owner,requestId);
        // 按会话、归属哈希和请求 ID 查找已提交轮次，支撑幂等处理。
        return commits.find(assistant.sessionId(),GuideTurnCommit.ownerHash(owner),requestId).orElseThrow().snapshot();
    }
    // 核对当前导购状态的版本或提交快照，阻止旧偏好继续参与写入和生成。
    private boolean current(GuideTurnCommit commit,ConversationOwner owner) {
        // 仅未过期且已成功投影的提交可作为当前生成依据。
        if (commit.projectionStatus()!=GuideTurnCommit.ProjectionStatus.APPLIED || !commit.expiresAt().isAfter(now())) return false;
        // 读取当前归属的短期导购状态，供版本及快照核对。
        var state=states.read(commit.sessionId(),owner);var expected=commit.snapshot();
        // 要求当前版本、轮次与全部槽位 JSON 同时匹配已提交快照。
        return Objects.equals(state.revision(),expected.revision()) && state.guideRound()==expected.guideRound()
                && mapper.valueToTree(state.guideSlots()).equals(mapper.valueToTree(expected.guideSlots()));
    }
    // 同时返回助手消息与本次是否首次领取生成权。
    public record GenerationStart(ChatMessage assistant,boolean claimed) { }
    // 校验归属并规范化外部会话编号。
    private ChatSession owned(String value,ConversationOwner owner) {
        // 缺少归属证明时立即拒绝，禁止无身份会话读写。
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
        // 规范化外部编号后按当前归属锁定有效会话。
        return ownedSession(parseSessionNo(value),owner);
    }
    // 按归属获取仍有效的会话并锁定，必要时协调已提交的导购投影。
    private ChatSession ownedSession(String no,ConversationOwner owner) {
        // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
        return sessions.findOwnedActiveSessionForUpdate(no,owner,now())
                .orElseThrow(this::sessionNotFound);
    }
    // 规范化并验证外部会话编号，拒绝不符合 ULID 字符格式的值。
    private String parseSessionNo(String value) {
        // 根据当前是否提供有效值选择规范化后的会话外部编号，保留缺省或降级语义。
        String no=value==null?"":value.strip().toUpperCase(Locale.ROOT);
        // 将当前校验、权限或依赖失败转换为统一接口错误。
        if (!no.matches("[0-9A-HJKMNP-TV-Z]{26}")) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid sessionId.");
        // 返回规范化后的会话外部编号。
        return no;
    }
    // 读取当前登录主体并查询其现行会话管理权限，依赖失败时拒绝访问。
    private long authorize() {
        // 从当前认证上下文取得登录主体，不接受请求中自报的用户 ID。
        long actor = principals.current().filter(principal -> principal.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        try {
            // 拒绝当前主体无权管理的会话操作。
            if (!sessions.canManageOwnSession(actor)) throw denied();
            // 返回从当前认证主体读取的用户 ID。
            return actor;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException exception) {
            // 将当前校验、权限或依赖失败转换为统一接口错误；把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "Assistant session permission is currently unavailable.");
        }
    }
    // 重新确认当前主体与权限，避免操作期间的权限变化被忽略。
    private void recheck(long actor) {
        // 从当前认证主体读取用户 ID 并验证现行会话管理权限；拒绝当前主体无权管理的会话操作。
        if (authorize() != actor) throw denied();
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
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Conversation session was not found.");
    }
    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException prepareUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide turn prepare is currently unavailable.");
    }
    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException claimUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide generation claim is currently unavailable.");
    }
    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException projectUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide turn project is currently unavailable.");
    }
    // 对版本、消息及请求范围的确定编码计算 SHA-256，识别幂等键复用。
    private String hash(String revision,String message,String productId,String constraints) {
        // Preserve the V16 internal null-scope encoding; non-null chat scope is part of idempotency too.
        // 根据当前是否提供有效值选择将参与幂等计算或解析的输入，保留缺省或降级语义。
        Object input=productId==null && constraints==null ? List.of(revision,message) : Arrays.asList(revision,message,productId,constraints);
        // 对确定编码计算 SHA-256，用于内容身份或幂等一致性检查。
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(encode(input).getBytes(StandardCharsets.UTF_8))); }
        // 报告系统依赖或内部事实不完整，阻止输出伪成功结果。
        catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException("SHA-256 is required."); }
    }
    // 序列化导购事实，编码失败时阻止提交不完整元数据。
    private String encode(Object value) {
        // 把本轮事实编码为 JSON，供持久化或受限模型输入使用。
        try { return mapper.writeValueAsString(value); }
        // 报告系统依赖或内部事实不完整，阻止输出伪成功结果。
        catch (com.fasterxml.jackson.core.JsonProcessingException ex) { throw new IllegalStateException("Cannot encode guide turn."); }
    }
    // 将可注入时钟转换为数据库使用的 UTC 时间。
    private LocalDateTime now() { return LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC); }
    // 创建偏好版本、提案或目录状态已变化的冲突错误。
    private ApiException conflict(String message) { return new ApiException(ErrorCode.STATE_CONFLICT,message); }
}
