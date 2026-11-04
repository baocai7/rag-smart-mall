package com.example.smartmall.knowledge.domain;

/** Current SQL authority for B06/B07 management, independent of B08 publication. */
public interface KnowledgeManagementAccess {
    String currentManagerRole(long actorId);
}
