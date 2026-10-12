package com.example.smartmall.knowledge.domain;

import java.time.LocalDateTime;
import java.util.List;

public interface KnowledgeChunkWriteRepository {

    /**
     * Registers verified ES chunks idempotently. Existing rows must describe the same payload;
     * mismatches are rejected instead of being silently overwritten.
     */
    void registerIndexed(long sourceId, long versionId, List<KnowledgeIndexedChunk> chunks,
            LocalDateTime indexedAt);
}
