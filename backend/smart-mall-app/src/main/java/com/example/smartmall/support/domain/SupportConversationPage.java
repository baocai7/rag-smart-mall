package com.example.smartmall.support.domain;

import java.time.LocalDateTime;
import java.util.List;

public record SupportConversationPage(List<Item> items, long total, int page, int size) {
    public record Item(String sessionNo, String status, boolean aiPaused, LocalDateTime lastMessageAt,
            String intent, String traceStatus, String satisfaction, Boolean knowledgeHit, Boolean toolFailed) { }
}
