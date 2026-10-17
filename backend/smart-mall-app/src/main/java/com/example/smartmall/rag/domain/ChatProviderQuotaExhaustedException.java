package com.example.smartmall.rag.domain;

/** Sanitized quota failure; provider response details never cross the domain boundary. */
public final class ChatProviderQuotaExhaustedException extends ChatProviderUnavailableException {

    private static final long serialVersionUID = 1L;

    public ChatProviderQuotaExhaustedException() {
        super("CHAT_PROVIDER_QUOTA_EXHAUSTED: Chat provider quota is unavailable.");
    }
}
