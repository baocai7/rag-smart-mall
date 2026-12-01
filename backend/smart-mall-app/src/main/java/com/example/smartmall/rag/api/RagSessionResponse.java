package com.example.smartmall.rag.api;

// 引入 ChatSession，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.domain.ChatSession;

// 会话公开响应，使用公开会话号，隐藏内部用户和数据库版本字段。
public record RagSessionResponse(
        // 所属会话标识，连接消息与会话。
        String sessionId,
        // 展示标题。
        String title,
        // 该记录当前业务状态，状态流转由服务层约束。
        String status,
        // 关联商品标识，未限定商品时允许为空。
        String productId,
        // 记录创建时间。
        String createdAt,
        // 会话或提交有效截止时间。
        String expiresAt) {

    // 将会话数据库对象裁剪成公开响应，并规范 ID 与可空时间字段。
    public static RagSessionResponse from(ChatSession session) {
        // 按公开会话号、标题、状态、商品和时间组成响应。
        return new RagSessionResponse(
                // 使用公开会话号，不返回数据库主键。
                session.sessionNo(),
                // 保留会话展示标题。
                session.title(),
                // 返回当前会话状态。
                session.status(),
                // 有商品关联时转为字符串 ID，没有则返回 null。
                session.productId() == null ? null : Long.toUnsignedString(session.productId()),
                // 将会话创建时间转换为 ISO 文本。
                session.createdAt().toString(),
                // 过期时间可空，存在时转换为 ISO 文本。
                session.expiresAt() == null ? null : session.expiresAt().toString());
    }
}
