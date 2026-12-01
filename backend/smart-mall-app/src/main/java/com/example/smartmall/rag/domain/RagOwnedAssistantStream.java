package com.example.smartmall.rag.domain;

/** Owner-authorized database identity needed to reconnect one assistant stream. */
// 经过所有者授权后得到的助手流身份，用于安全重连与回放。
public record RagOwnedAssistantStream(
        // 本次请求追踪号，用于关联流事件和审计。
        String traceId,
        // 对外会话编号，避免直接暴露数据库主键。
        String sessionNo,
        // 对外消息编号，用于反馈和历史消息定位。
        String messageNo,
        // 该记录当前业务状态，状态流转由服务层约束。
        ChatMessageStatus status) {
}
