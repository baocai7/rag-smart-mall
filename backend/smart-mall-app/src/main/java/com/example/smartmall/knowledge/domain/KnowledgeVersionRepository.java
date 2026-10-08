package com.example.smartmall.knowledge.domain;

public interface KnowledgeVersionRepository {

    KnowledgeVersionPage findPage(KnowledgeVersionQuery query);
}
