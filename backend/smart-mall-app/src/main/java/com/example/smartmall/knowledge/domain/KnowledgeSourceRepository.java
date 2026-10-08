package com.example.smartmall.knowledge.domain;

public interface KnowledgeSourceRepository {

    KnowledgeSourcePage findPage(KnowledgeSourceQuery query);
}
