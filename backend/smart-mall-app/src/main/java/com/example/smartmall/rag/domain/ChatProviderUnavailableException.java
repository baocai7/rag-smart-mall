package com.example.smartmall.rag.domain;

/** Sanitized provider failure; transport and response bodies are intentionally not retained. */
public class ChatProviderUnavailableException extends IllegalStateException {

    private static final long serialVersionUID = 1L;

    public ChatProviderUnavailableException() {
        super("CHAT_PROVIDER_UNAVAILABLE: Chat provider is temporarily unavailable.");
    }

    public ChatProviderUnavailableException(String message) {
        super(message);
    }
}
