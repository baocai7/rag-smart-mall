package com.example.smartmall.rag.api;

import com.example.smartmall.rag.domain.ChatSession;
import java.util.List;

public record RagSessionPageResponse(List<RagSessionResponse> items, boolean hasMore) {

    public static RagSessionPageResponse from(List<ChatSession> sessions, int limit) {
        return new RagSessionPageResponse(
                sessions.stream().map(RagSessionResponse::from).toList(), sessions.size() == limit);
    }
}
