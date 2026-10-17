package com.example.smartmall.rag.api;

import com.example.smartmall.rag.domain.ChatSession;

public record RagSessionResponse(
        String sessionId,
        String title,
        String status,
        String productId,
        String createdAt,
        String expiresAt) {

    public static RagSessionResponse from(ChatSession session) {
        return new RagSessionResponse(
                session.sessionNo(),
                session.title(),
                session.status(),
                session.productId() == null ? null : Long.toUnsignedString(session.productId()),
                session.createdAt().toString(),
                session.expiresAt() == null ? null : session.expiresAt().toString());
    }
}
