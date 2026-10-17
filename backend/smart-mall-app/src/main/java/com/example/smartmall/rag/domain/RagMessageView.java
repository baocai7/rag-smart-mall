package com.example.smartmall.rag.domain;

import java.time.LocalDateTime;
import java.util.List;

public record RagMessageView(
        String messageNo,
        int sequenceNo,
        ChatSenderType senderType,
        String content,
        ChatMessageStatus status,
        LocalDateTime createdAt,
        List<RagMessageCitation> citations) {

    public RagMessageView {
        citations = citations == null ? List.of() : List.copyOf(citations);
    }
}
