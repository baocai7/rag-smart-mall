package com.example.smartmall.rag.domain;

// 引入 LocalDateTime，提供时间、集合、数值或传输等基础类型。
import java.time.LocalDateTime;

// 聊天会话的数据库快照，保存所属用户、关联商品、有效期及乐观版本。
public record ChatSession(
        // 数据库主键，区别于对外公开编号。
        long id,
        // 对外会话编号，避免直接暴露数据库主键。
        String sessionNo,
        // 关联登录用户标识，访客场景可为空。
        Long userId,
        // 关联商品标识，未限定商品时允许为空。
        Long productId,
        // 展示标题。
        String title,
        // 该记录当前业务状态，状态流转由服务层约束。
        String status,
        // 会话最近消息时间。
        LocalDateTime lastMessageAt,
        // 会话或提交有效截止时间。
        LocalDateTime expiresAt,
        // 数据库并发控制或配置版本号。
        int version,
        // 记录创建时间。
        LocalDateTime createdAt,
        // 记录最后更新时间。
        LocalDateTime updatedAt) {
}
