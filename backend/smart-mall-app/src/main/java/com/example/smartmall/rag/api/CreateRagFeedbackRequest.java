package com.example.smartmall.rag.api;

// 引入 Min，提供输入字段的格式与长度校验。
import jakarta.validation.constraints.Min;
// 引入 NotBlank，提供输入字段的格式与长度校验。
import jakarta.validation.constraints.NotBlank;
// 引入 Pattern，提供输入字段的格式与长度校验。
import jakarta.validation.constraints.Pattern;
// 引入 Size，提供输入字段的格式与长度校验。
import jakarta.validation.constraints.Size;

// 新增反馈的 HTTP 输入，约束目标消息、评分下界、原因和评论长度。
public record CreateRagFeedbackRequest(
        // 消息标识，公开接口使用消息号。
        @NotBlank @Pattern(regexp = "[0-9A-HJKMNP-TV-Z]{26}") String messageId,
        // 反馈评分，具体允许值由业务服务进一步校验。
        @Min(-1) int rating,
        // 受控业务原因代码。
        @Size(max = 32) String reason,
        // 用户提交的补充反馈文本。
        @Size(max = 1_000) String comment) {
}
