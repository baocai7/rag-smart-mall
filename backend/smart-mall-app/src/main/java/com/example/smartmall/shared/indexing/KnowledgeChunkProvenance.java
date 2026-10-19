package com.example.smartmall.shared.indexing;

public record KnowledgeChunkProvenance(int chunkNo, String documentId, String contentHash,
        Integer pageFrom, Integer pageTo) { }
