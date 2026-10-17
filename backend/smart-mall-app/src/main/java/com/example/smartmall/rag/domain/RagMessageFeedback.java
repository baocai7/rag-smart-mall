package com.example.smartmall.rag.domain;

import java.time.LocalDateTime;

public record RagMessageFeedback(
        long id,
        String messageNo,
        long messageId,
        long userId,
        int rating,
        RagFeedbackReason reason,
        String comment,
        LocalDateTime createdAt) {
}
