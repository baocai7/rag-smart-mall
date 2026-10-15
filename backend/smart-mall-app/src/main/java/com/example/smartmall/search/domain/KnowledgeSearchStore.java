package com.example.smartmall.search.domain;

public interface KnowledgeSearchStore {
    KnowledgeSearchPage search(KnowledgeSearchIndexContract contract, KnowledgeSearchQuery query);
}
