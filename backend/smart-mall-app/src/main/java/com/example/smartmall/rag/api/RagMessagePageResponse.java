package com.example.smartmall.rag.api;

import com.example.smartmall.rag.domain.RagMessageView;
import java.util.List;

public record RagMessagePageResponse(List<RagMessageResponse> items, boolean hasMore) {

    public static RagMessagePageResponse from(List<RagMessageView> messages, int limit) {
        boolean hasMore = messages.size() > limit;
        List<RagMessageView> page = hasMore ? messages.subList(0, limit) : messages;
        return new RagMessagePageResponse(page.stream().map(RagMessageResponse::from).toList(), hasMore);
    }
}
