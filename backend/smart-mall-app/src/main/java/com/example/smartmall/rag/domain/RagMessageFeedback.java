package com.example.smartmall.rag.domain;

import java.time.LocalDateTime;

public record RagMessageFeedback(
        long id,
        String messageNo,
        long messageId,
        Long userId,
        int rating,
        RagFeedbackReason reason,
        String comment,
        LocalDateTime createdAt) {
}
