package com.example.smartmall.shared.indexing;

import java.util.List;

/** Read-only publication gate against the current knowledge read alias. */
public interface KnowledgeVersionIndexVerificationPort {
    boolean verify(String sourceId, String versionId, int indexVersion, List<KnowledgeChunkProvenance> chunks);
}
