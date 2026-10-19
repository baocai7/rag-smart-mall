package com.example.smartmall.shared.indexing;

/** Make a verified physical index readable without replacing another index generation. */
public interface KnowledgeIndexReadAliasPort {
    int ensureReadable(String verifiedPhysicalIndex);
}
