package com.example.smartmall.knowledge.domain;

import java.util.List;

public record KnowledgeVersionPublication(long versionId, long sourceId, int sourceVersion,
        String status, String sourceStatus, int indexVersion, int chunkCount, List<KnowledgeIndexedChunk> chunks) {
    public KnowledgeVersionPublication {
        chunks = List.copyOf(chunks);
    }
}
