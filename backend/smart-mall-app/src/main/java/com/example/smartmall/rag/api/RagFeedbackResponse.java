package com.example.smartmall.rag.api;

// 引入 RagMessageFeedback，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.domain.RagMessageFeedback;

// 将消息反馈映射为 HTTP 响应，数据库数值 ID 转为字符串供前端安全使用。
public record RagFeedbackResponse(
        // 反馈记录对外字符串 ID。
        String feedbackId,
        // 消息标识，公开接口使用消息号。
        String messageId,
        // 反馈评分，具体允许值由业务服务进一步校验。
        int rating,
        // 受控业务原因代码。
        String reason,
        // 用户提交的补充反馈文本。
        String comment,
        // 记录创建时间。
        String createdAt) {

    // 把领域反馈转换为前端响应；ID 用字符串、时间用 ISO 文本。
    public static RagFeedbackResponse from(RagMessageFeedback feedback) {
        // 组合公开消息号、评分、可空原因及评论，隐藏数据库消息主键。
        return new RagFeedbackResponse(
                // 用字符串表示反馈主键，避免 JavaScript 大整数精度损失。
                Long.toUnsignedString(feedback.id()), feedback.messageNo(), feedback.rating(),
                // 可空原因安全转枚举名称，同时保留评论。
                feedback.reason() == null ? null : feedback.reason().name(), feedback.comment(),
                // 将创建时间转为可序列化的时间文本。
                feedback.createdAt().toString());
    }
}
