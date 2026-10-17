package com.example.smartmall.rag.api;

import com.example.smartmall.rag.domain.RagMessageFeedback;

public record RagFeedbackResponse(
        String feedbackId,
        String messageId,
        int rating,
        String reason,
        String comment,
        String createdAt) {

    public static RagFeedbackResponse from(RagMessageFeedback feedback) {
        return new RagFeedbackResponse(
                Long.toUnsignedString(feedback.id()), feedback.messageNo(), feedback.rating(),
                feedback.reason() == null ? null : feedback.reason().name(), feedback.comment(),
                feedback.createdAt().toString());
    }
}
