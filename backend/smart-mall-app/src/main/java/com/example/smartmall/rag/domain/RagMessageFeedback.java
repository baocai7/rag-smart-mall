package com.example.smartmall.rag.domain;

// 引入 LocalDateTime，提供时间、集合、数值或传输等基础类型。
import java.time.LocalDateTime;

// 用户对指定消息的评分、原因和评论记录。
public record RagMessageFeedback(
        // 数据库主键，区别于对外公开编号。
        long id,
        // 对外消息编号，用于反馈和历史消息定位。
        String messageNo,
        // 消息标识，公开接口使用消息号。
        long messageId,
        // 关联登录用户标识，访客场景可为空。
        Long userId,
        // 反馈评分，具体允许值由业务服务进一步校验。
        int rating,
        // 受控业务原因代码。
        RagFeedbackReason reason,
        // 用户提交的补充反馈文本。
        String comment,
        // 记录创建时间。
        LocalDateTime createdAt) {
}
