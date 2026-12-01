package com.example.smartmall.rag.domain;

// 引入 LocalDateTime，提供时间、集合、数值或传输等基础类型。
import java.time.LocalDateTime;

/** Redacted request-level facts that are safe to persist for RAG observability. */
// 请求级 RAG 事实快照，包含原问题供持久化服务计算摘要；不能直接作为数据库记录写入。
public record TraceSnapshot(
        // 本次请求追踪号，用于关联流事件和审计。
        String traceId,
        // 当前请求原始问题，持久化前需转为摘要。
        String queryText,
        // 所属会话标识，连接消息与会话。
        Long sessionId,
        // 关联登录用户标识，访客场景可为空。
        Long userId,
        // 本轮用户消息的数据库 ID。
        Long userMessageId,
        // 本轮助手消息的数据库 ID。
        Long assistantMessageId,
        // 实际处理路由代码。
        String route,
        // 该记录当前业务状态，状态流转由服务层约束。
        String status,
        // 聊天模型配置档案 ID。
        Long chatModelProfileId,
        // 向量模型配置档案 ID。
        Long embeddingModelProfileId,
        // 本轮使用的提示词版本 ID。
        Long promptVersionId,
        // 检索索引版本标识。
        String indexVersion,
        // 检索请求的候选上限。
        int retrievalTopK,
        // 实际用于回答的证据条数。
        int evidenceCount,
        // 工具调用次数。
        int toolCount,
        // 检索阶段耗时毫秒数。
        int retrievalMs,
        // 工具阶段耗时毫秒数。
        int toolMs,
        // 从请求开始到首个输出片段的耗时。
        int firstTokenMs,
        // 模型生成阶段耗时毫秒数。
        int generationMs,
        // 整个请求总耗时毫秒数。
        int totalMs,
        // 模型输入 Token 统计。
        int inputTokens,
        // 模型输出 Token 统计。
        int outputTokens,
        // 失败时的稳定业务错误码。
        String errorCode,
        // 记录创建时间。
        LocalDateTime createdAt,
        // 生成或请求完成时间。
        LocalDateTime completedAt) {
}
