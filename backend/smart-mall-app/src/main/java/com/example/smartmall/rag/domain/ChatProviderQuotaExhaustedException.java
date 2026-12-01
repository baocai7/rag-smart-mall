package com.example.smartmall.rag.domain;

/** Sanitized quota failure; provider response details never cross the domain boundary. */
// 明确区分聊天供应商额度耗尽，避免上层把此类故障当成普通暂时不可用。
public final class ChatProviderQuotaExhaustedException extends ChatProviderUnavailableException {

    // 固定异常序列化版本，保持同类异常的序列化标识稳定。
    private static final long serialVersionUID = 1L;

    // 构造可识别且不携带原始响应的额度耗尽异常。
    public ChatProviderQuotaExhaustedException() {
        // 使用固定额度错误码及说明，便于生成链路选择降级策略。
        super("CHAT_PROVIDER_QUOTA_EXHAUSTED: Chat provider quota is unavailable.");
    }
}
