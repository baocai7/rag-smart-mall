package com.example.smartmall.rag.domain;

/** Sanitized provider failure; transport and response bodies are intentionally not retained. */
// 对外统一聊天供应商故障，不持有原始传输异常及响应正文。
public class ChatProviderUnavailableException extends IllegalStateException {

    // 固定异常序列化版本，保持同类异常的序列化标识稳定。
    private static final long serialVersionUID = 1L;

    // 创建带稳定供应商不可用代码的默认异常。
    public ChatProviderUnavailableException() {
        // 把安全的错误说明交给异常基类，不保留供应商原始原因。
        super("CHAT_PROVIDER_UNAVAILABLE: Chat provider is temporarily unavailable.");
    }

    // 允许内部使用已脱敏的明确错误说明。
    public ChatProviderUnavailableException(String message) {
        // 把安全的错误说明交给异常基类，不保留供应商原始原因。
        super(message);
    }
}
