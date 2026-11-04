package com.example.smartmall.knowledge.domain;

public interface KnowledgeVersionActionReceiptRepository {
    KnowledgeVersionActionObservation observe(long actorId, KnowledgeVersionActionConsent consent);
}
