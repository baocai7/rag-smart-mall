package com.example.smartmall.knowledge.domain;

/** MySQL provenance row written only after the corresponding ES document was verified. */
public record KnowledgeIndexedChunk(
        int chunkNo,
        Integer pageFrom,
        Integer pageTo,
        int tokenCount,
        String contentHash,
        String esDocumentId) {

    public KnowledgeIndexedChunk {
        if (chunkNo < 1 || tokenCount < 0 || contentHash == null
                || !contentHash.matches("[0-9a-fA-F]{64}")
                || esDocumentId == null || esDocumentId.isBlank()) {
            throw new IllegalArgumentException("Indexed chunk metadata is invalid.");
        }
        if ((pageFrom == null) != (pageTo == null)
                || (pageFrom != null && (pageFrom < 1 || pageTo < pageFrom))) {
            throw new IllegalArgumentException("Indexed chunk page range is invalid.");
        }
        contentHash = contentHash.toLowerCase(java.util.Locale.ROOT);
        esDocumentId = esDocumentId.trim();
    }
}
