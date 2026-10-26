package com.example.smartmall.rag.application;

import java.util.Collection;
import java.util.Map;

/** Reads stable source/version labels for citation snapshots without exposing search storage types. */
public interface RagKnowledgeSourceMetadataPort {

    Map<String, SourceMetadata> findActiveByVersionIds(Collection<String> versionIds);

    /** ES document IDs are opaque; resolve registered database chunk IDs before constructing citations. */
    default Map<String, ChunkMetadata> findActiveChunksByDocumentIds(Collection<String> documentIds) {
        return Map.of();
    }

    record ChunkMetadata(long chunkId, String documentId, String sourceId, String versionId,
            String contentHash, Integer pageFrom, Integer pageTo) {
        public ChunkMetadata {
            if (chunkId <= 0 || documentId == null || documentId.isBlank() || documentId.length() > 128
                    || sourceId == null || sourceId.isBlank() || versionId == null || versionId.isBlank()
                    || contentHash == null || !contentHash.matches("[0-9a-f]{64}")) {
                throw new IllegalArgumentException("Knowledge chunk metadata is invalid.");
            }
        }
    }

    record SourceMetadata(String sourceId, String versionId, String sourceTitle, int sourceVersion, String productId) {
        public SourceMetadata(String sourceId,String versionId,String sourceTitle,int sourceVersion) {
            this(sourceId,versionId,sourceTitle,sourceVersion,null);
        }
        public SourceMetadata {
            if (sourceId == null || sourceId.isBlank() || versionId == null || versionId.isBlank()
                    || sourceTitle == null || sourceTitle.isBlank() || sourceTitle.length() > 255
                    || sourceVersion < 1) {
                throw new IllegalArgumentException("Knowledge source metadata is invalid.");
            }
        }
    }
}
