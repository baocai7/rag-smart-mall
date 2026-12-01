// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.*;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.*;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Propagation;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Transactional;

/** Reconciles previously committed intents while the caller holds the current ownership row lock. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 调用方持有归属行锁时，把尚未投影的 MySQL 提交意图协调到 Redis。
public class GuideTurnProjectionService {
    // 保存导购轮次提交仓储。
    private final GuideTurnCommitRepository commits;
    // 保存短期导购状态存储。
    private final GuideStateStore states;
    // 保存可注入的时钟。
    private final Clock clock;
    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public GuideTurnProjectionService(GuideTurnCommitRepository commits,GuideStateStore states,Clock clock) {
        // 装配导购轮次提交仓储、短期导购状态存储、可注入的时钟。
        this.commits=commits;this.states=states;this.clock=clock;
    }
    // 要求调用方已开启事务并持有会话归属行锁。
    @Transactional(propagation=Propagation.MANDATORY)
    // 按提交顺序投影未完成意图，过期意图标为被取代，并记录投影结果。
    public void reconcile(ChatSession session,ConversationOwner owner) {
        // 按当前会话与归属读取仍等待投影的持久化意图。
        for (var commit:commits.pending(session.id(),GuideTurnCommit.ownerHash(owner))) {
            // 计算有效期剩余时长，不延长原有会话或提交寿命。
            var remaining=Duration.between(clock.instant(),commit.expiresAt().toInstant(ZoneOffset.UTC));
            // 提交剩余寿命不足一毫秒时直接视为被取代；否则按基础版本投影已落库的新状态。
            var outcome=remaining.toMillis()<1 ? GuideTurnCommit.ProjectionStatus.SUPERSEDED
                    : states.projectCommitted(session.id(),owner,commit.baseRevision(),commit.snapshot(),remaining);
            // 统一以 UTC 时间写入数据库事实，避免服务器时区影响。
            commits.projected(commit.id(),outcome,LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC));
        }
    }
}
