package com.example.smartmall.knowledge.domain;

public interface KnowledgeSourceWriteRepository {

    KnowledgeSourceSummary findById(long id);

    boolean productAvailable(long productId);

    void insert(long id, String sourceCode, Long productId, String sourceType,
            String title, String description, long createdBy);
}
