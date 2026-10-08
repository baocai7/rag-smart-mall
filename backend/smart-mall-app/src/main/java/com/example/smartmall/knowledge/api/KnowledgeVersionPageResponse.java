package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.domain.KnowledgeVersionPage;
import java.util.List;

public record KnowledgeVersionPageResponse(
        List<KnowledgeVersionResponse> items,
        long total,
        int page,
        int size) {

    public static KnowledgeVersionPageResponse from(KnowledgeVersionPage page) {
        return new KnowledgeVersionPageResponse(
                page.items().stream().map(KnowledgeVersionResponse::from).toList(),
                page.total(),
                page.page(),
                page.size());
    }
}
