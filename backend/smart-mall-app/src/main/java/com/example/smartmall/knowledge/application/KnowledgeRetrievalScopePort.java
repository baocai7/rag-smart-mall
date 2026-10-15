package com.example.smartmall.knowledge.application;

import java.util.List;

/** Exposes the MySQL-authoritative set of fully indexed ACTIVE versions to retrieval. */
public interface KnowledgeRetrievalScopePort {
    List<String> findVerifiedActiveVersionIds(String sourceId, String productId, int limit);
}
