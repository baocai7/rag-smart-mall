package com.example.smartmall.search.domain;

public interface KnowledgeIndexStore {
    void write(KnowledgeSearchIndexContract contract, KnowledgeIndexSnapshot snapshot);
    void verify(KnowledgeSearchIndexContract contract, KnowledgeIndexSnapshot snapshot);
}
