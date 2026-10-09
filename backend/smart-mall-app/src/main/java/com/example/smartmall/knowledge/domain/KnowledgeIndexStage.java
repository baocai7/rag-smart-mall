package com.example.smartmall.knowledge.domain;

public enum KnowledgeIndexStage {
    PENDING,
    PARSE,
    SPLIT,
    EMBED,
    WRITE_ES,
    VERIFY,
    SWITCH_ALIAS,
    DONE
}
