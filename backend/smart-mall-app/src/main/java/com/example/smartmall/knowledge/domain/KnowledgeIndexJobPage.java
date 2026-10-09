package com.example.smartmall.knowledge.domain;

import java.util.List;

public record KnowledgeIndexJobPage(
        List<KnowledgeIndexJobSummary> items,
        long total,
        int page,
        int size) {
}
