// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.*;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.Clock;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.LocalDateTime;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.ZoneOffset;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.List;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.Objects;
// 引入后台执行与调度能力，限制任务期限并处理线程取消。
import java.util.concurrent.CancellationException;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Transactional;

/** Commits the answer, trace, hits and citations together, before any citation/DONE transport event. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 在同一事务内提交回答、追踪、检索命中和引用；完成事件由调用方在事务之后发送。
public class RagAnswerCompletionService {
    // 保存当前模块持久化端口。
    private final RagConversationRepository repository;
    // 保存会话及消息持久化边界。
    private final RagConversationService conversations;
    // 保存脱敏追踪与引用持久化服务。
    private final RagTracePersistenceService traces;
    // 保存可注入的时钟。
    private final Clock clock;

    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public RagAnswerCompletionService(RagConversationRepository repository, RagConversationService conversations,
            RagTracePersistenceService traces, Clock clock) {
        // 装配当前模块持久化端口。
        this.repository = repository;
        // 装配会话及消息持久化边界。
        this.conversations = conversations;
        // 装配脱敏追踪与引用持久化服务。
        this.traces = traces;
        // 装配可注入的时钟。
        this.clock = clock;
    }

    // 在数据库事务内执行本方法，使关联消息与事实写入共同提交或回滚。
    @Transactional
    // 以普通回答完成入口原子提交消息、追踪、候选与引用。
    public void complete(ChatMessage assistant, ConversationOwner owner, String answer, TraceSnapshot trace,
            List<RagRetrievalCandidate> candidates, List<CitationSnapshot> citations, Runnable checkCancelled) {
        // 交给统一完成事务入口，按调用场景传递证据、历史元数据和导购栅栏。
        completeLocked(assistant,owner,answer,trace,candidates,citations,checkCancelled,()->{},null);
    }

    // 在数据库事务内执行本方法，使关联消息与事实写入共同提交或回滚。
    @Transactional
    // 提交回答时额外执行导购版本栅栏，阻止过时生成结果落库。
    public void completeFenced(ChatMessage assistant, ConversationOwner owner, String answer, TraceSnapshot trace,
            List<RagRetrievalCandidate> candidates, List<CitationSnapshot> citations, Runnable checkCancelled,Runnable checkGuide) {
        // 交给统一完成事务入口，按调用场景传递证据、历史元数据和导购栅栏。
        completeLocked(assistant,owner,answer,trace,candidates,citations,checkCancelled,Objects.requireNonNull(checkGuide),null);
    }

    // 在数据库事务内执行本方法，使关联消息与事实写入共同提交或回滚。
    @Transactional
    // 保存不含引用的导购计划及其历史元数据。
    public void completeGuidePlan(ChatMessage assistant,ConversationOwner owner,String answer,TraceSnapshot trace,
            String metadata,Runnable checkCancelled,Runnable checkGuide) {
        // 交给统一完成事务入口，按调用场景传递证据、历史元数据和导购栅栏。
        completeLocked(assistant,owner,answer,trace,List.of(),List.of(),checkCancelled,Objects.requireNonNull(checkGuide),metadata);
    }

    // 在数据库事务内执行本方法，使关联消息与事实写入共同提交或回滚。
    @Transactional
    // 保存导购计划、资料摘录、引用和历史元数据。
    public void completeGuidePlanWithEvidence(ChatMessage assistant,ConversationOwner owner,String answer,TraceSnapshot trace,
            List<RagRetrievalCandidate> candidates,List<CitationSnapshot> citations,String metadata,Runnable checkCancelled,Runnable checkGuide) {
        // 交给统一完成事务入口，按调用场景传递证据、历史元数据和导购栅栏。
        completeLocked(assistant,owner,answer,trace,candidates,citations,checkCancelled,Objects.requireNonNull(checkGuide),metadata);
    }

    // 先锁定当前归属会话并检查取消及导购状态，再原子保存回答和证据追踪。
    private void completeLocked(ChatMessage assistant, ConversationOwner owner, String answer, TraceSnapshot trace,
            List<RagRetrievalCandidate> candidates, List<CitationSnapshot> citations, Runnable checkCancelled,Runnable checkGuide,String metadata) {
        // 要求助手、会话、归属、追踪号和完成状态互相一致，防止把其他轮次事实提交到本消息。
        if (assistant == null || owner == null || trace == null || checkCancelled == null
                || assistant.senderType() != ChatSenderType.ASSISTANT
                || !Objects.equals(trace.assistantMessageId(), assistant.id())
                || !Objects.equals(trace.sessionId(), assistant.sessionId())
                || !Objects.equals(trace.userId(), owner.userId())
                || !Objects.equals(trace.traceId(), assistant.traceId()) || !"COMPLETED".equals(trace.status())) {
            // 拒绝不符合该业务对象或参数契约的输入。
            throw new IllegalArgumentException("Answer completion facts do not match the assistant message.");
        }
        // 在事务关键点检查取消，取消异常会阻止本次回答提交。
        checkCancelled.run();
        // Use the same session-first lock as append, feedback, ownership claim and deletion.
        // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
        var session = repository.findOwnedActiveSessionForUpdate(assistant.sessionId(), owner,
                LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
        // 以取消异常终止旧工作，避免继续提交不再有效的结果。
        if (session.isEmpty()) throw new CancellationException("Conversation is no longer active for this owner.");
        // 在事务关键点检查取消，取消异常会阻止本次回答提交。
        checkCancelled.run();
        // Current ownership/state is fenced before the status changes, while reset/claim writers are excluded.
        // 在会话行锁内再次复核导购状态，随后才允许改变消息终态。
        checkGuide.run();
        // 按预期状态迁移助手消息，避免并发终态相互覆盖。
        conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.STREAMING,
                ChatMessageStatus.COMPLETED, answer, trace.outputTokens(), metadata);
        // 校验并保存追踪、命中和引用，和回答状态共享当前事务。
        traces.persist(trace, candidates, citations);
        // 在事务关键点检查取消，取消异常会阻止本次回答提交。
        checkCancelled.run();
    }
}
