package com.example.smartmall.rag.domain;

/** Owner-authorized database identity needed to reconnect one assistant stream. */
public record RagOwnedAssistantStream(
        String traceId,
        String sessionNo,
        String messageNo,
        ChatMessageStatus status) {
}
