package com.example.smartmall.rag.domain;

// 引入 Duration，提供时间、集合、数值或传输等基础类型。
import java.time.Duration;

// 导购短期状态存储端口，提供带版本比较的更新和持久化提交投影。
public interface GuideStateStore {
    // 按会话及所有者读取当前状态，避免跨身份读取偏好。
    GuideStateSnapshot read(long sessionId, ConversationOwner owner);
    // 仅 expectedRevision 匹配时写入新槽位及轮次，同时设置生存期 ttl。
    GuideStateSnapshot compareAndSet(long sessionId, ConversationOwner owner, String expectedRevision,
            // 提案中待确认的完整偏好槽位。
            GuideSlots slots, int round, Duration ttl);

    /** Replays only a durable SQL intent. Missing/changed state is superseded, never restored. */
    // 将已落库提交投影到短期存储；状态丢失或版本变化时标为被取代，不恢复旧状态。
    GuideTurnCommit.ProjectionStatus projectCommitted(long sessionId, ConversationOwner owner,
            // 导购轮次提交前的基础版本；投影时还剩余的有效期。
            String baseRevision, GuideStateSnapshot next, Duration remainingTtl);
}
