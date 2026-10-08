package com.example.smartmall.knowledge.domain;

import java.util.List;

public record KnowledgeVersionPage(
        List<KnowledgeVersionSummary> items,
        long total,
        int page,
        int size) {
}
