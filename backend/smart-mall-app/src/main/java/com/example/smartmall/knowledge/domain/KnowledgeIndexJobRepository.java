package com.example.smartmall.knowledge.domain;

public interface KnowledgeIndexJobRepository {

    KnowledgeIndexJobPage findPage(KnowledgeIndexJobQuery query);
}
