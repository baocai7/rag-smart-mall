package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.domain.KnowledgeIndexJobPage;
import java.util.List;

public record KnowledgeIndexJobPageResponse(
        List<KnowledgeIndexJobResponse> items,
        long total,
        int page,
        int size) {

    public static KnowledgeIndexJobPageResponse from(KnowledgeIndexJobPage page) {
        return new KnowledgeIndexJobPageResponse(
                page.items().stream().map(KnowledgeIndexJobResponse::from).toList(),
                page.total(), page.page(), page.size());
    }
}
