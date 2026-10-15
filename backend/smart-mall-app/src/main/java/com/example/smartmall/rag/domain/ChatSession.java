package com.example.smartmall.rag.domain;

import java.time.LocalDateTime;

public record ChatSession(
        long id,
        String sessionNo,
        Long userId,
        Long productId,
        String title,
        String status,
        LocalDateTime lastMessageAt,
        LocalDateTime expiresAt,
        int version,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
