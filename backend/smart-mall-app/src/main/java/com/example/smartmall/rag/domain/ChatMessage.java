package com.example.smartmall.rag.domain;

// 引入 LocalDateTime，提供时间、集合、数值或传输等基础类型。
import java.time.LocalDateTime;

// 一条持久化聊天消息，关联会话、发送者、内容、生成状态及追踪信息。
public record ChatMessage(
        // 数据库主键，区别于对外公开编号。
        long id,
        // 对外消息编号，用于反馈和历史消息定位。
        String messageNo,
        // 所属会话标识，连接消息与会话。
        long sessionId,
        // 会话内消息顺序号，保证历史展示顺序。
        int sequenceNo,
        // 发送者类型，区分用户、助手、客服与系统。
        ChatSenderType senderType,
        // 发送消息的用户 ID，非用户消息允许为空。
        Long senderUserId,
        // 消息或提示词正文，供对应业务读取。
        String content,
        // 该记录当前业务状态，状态流转由服务层约束。
        ChatMessageStatus status,
        // 本次请求追踪号，用于关联流事件和审计。
        String traceId,
        // 消息记录的 Token 用量。
        int tokenCount,
        // 结构化业务元数据，不能视作公开原文直接输出。
        String metadataJson,
        // 记录创建时间。
        LocalDateTime createdAt) {
}
