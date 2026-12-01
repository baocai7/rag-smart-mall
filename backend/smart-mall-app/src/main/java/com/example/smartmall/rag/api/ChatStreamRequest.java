package com.example.smartmall.rag.api;

// 引入 NotBlank，提供输入字段的格式与长度校验。
import jakarta.validation.constraints.NotBlank;
// 引入 Pattern，提供输入字段的格式与长度校验。
import jakarta.validation.constraints.Pattern;
// 引入 Size，提供输入字段的格式与长度校验。
import jakarta.validation.constraints.Size;
// 引入 Valid，提供输入字段的格式与长度校验。
import jakarta.validation.Valid;

/** Validated input for the POST SSE assistant boundary. */
// POST SSE 输入：限制会话号、消息和约束长度；guideTurn 决定是否进入导购轮次链路。
public record ChatStreamRequest(
        // 所属会话标识，连接消息与会话。
        @NotBlank @Pattern(regexp = "[0-9A-HJKMNP-TV-Z]{26}") String sessionId,
        @NotBlank @Size(max = 4_000) String message,
        // 关联商品标识，未限定商品时允许为空。
        @Pattern(regexp = "[1-9][0-9]{0,19}") String productId,
        // 用户补充的文本约束。
        @Size(max = 2_000) String constraints,
        @Valid GuideTurnRequest guideTurn) {
    // 兼容不含导购轮次的普通聊天请求构造方式。
    public ChatStreamRequest(String sessionId,String message,String productId,String constraints) {
        // 将 guideTurn 设为空，表示使用普通 RAG 流链路。
        this(sessionId,message,productId,constraints,null);
    }
    // 导购轮次只接收幂等请求 UUID 与预期状态 UUID，避免旧请求覆盖新状态。
    public record GuideTurnRequest(
            // 客户端幂等请求 UUID，标识同一次导购动作。
            @NotBlank @Pattern(regexp="[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String requestId,
            // 客户端所见状态版本，防止覆盖较新的导购状态。
            @NotBlank @Pattern(regexp="[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String expectedRevision) { }
}
