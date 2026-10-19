package com.example.smartmall.rag.application;

import java.util.Collection;
import java.util.Map;

/** Reads stable source/version labels for citation snapshots without exposing search storage types. */
public interface RagKnowledgeSourceMetadataPort {

    Map<String, SourceMetadata> findActiveByVersionIds(Collection<String> versionIds);

    record SourceMetadata(String sourceId, String versionId, String sourceTitle, int sourceVersion) {
        public SourceMetadata {
            if (sourceId == null || sourceId.isBlank() || versionId == null || versionId.isBlank()
                    || sourceTitle == null || sourceTitle.isBlank() || sourceTitle.length() > 255
                    || sourceVersion < 1) {
                throw new IllegalArgumentException("Knowledge source metadata is invalid.");
            }
        }
    }
}
