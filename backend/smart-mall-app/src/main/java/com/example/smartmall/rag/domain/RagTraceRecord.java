package com.example.smartmall.rag.domain;

// 引入 LocalDateTime，提供时间、集合、数值或传输等基础类型。
import java.time.LocalDateTime;

/** Persistable trace fields. Unlike TraceSnapshot, this record never carries the raw query. */
// 可入库的 RAG 追踪记录，用查询摘要代替原始用户问题。
public record RagTraceRecord(
        // 本次请求追踪号，用于关联流事件和审计。
        String traceId,
        // 原始查询的摘要，避免持久化敏感问题原文。
        byte[] queryHash,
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

    // 写入追踪对象时复制查询摘要，避免调用方改动持久化身份。
    public RagTraceRecord {
        // 摘要允许为空，非空时复制独立字节数组。
        queryHash = queryHash == null ? null : queryHash.clone();
    }

    // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
    @Override
    // 覆盖默认访问器，避免暴露内部可变摘要数组。
    public byte[] queryHash() {
        // 返回摘要副本，调用方修改副本不会影响追踪记录。
        return queryHash == null ? null : queryHash.clone();
    }
}
