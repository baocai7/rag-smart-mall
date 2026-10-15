package com.example.smartmall.rag.domain;

import java.time.LocalDateTime;

public record ChatMessage(
        long id,
        String messageNo,
        long sessionId,
        int sequenceNo,
        ChatSenderType senderType,
        Long senderUserId,
        String content,
        ChatMessageStatus status,
        String traceId,
        int tokenCount,
        String metadataJson,
        LocalDateTime createdAt) {
}
