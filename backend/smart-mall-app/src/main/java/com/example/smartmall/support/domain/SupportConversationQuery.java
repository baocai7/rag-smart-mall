package com.example.smartmall.support.domain;

import java.time.LocalDateTime;

public record SupportConversationQuery(LocalDateTime from, LocalDateTime to, String intent,
        String satisfaction, Boolean knowledgeHit, Boolean toolFailed, String status, int page, int size) { }
