package com.example.smartmall.search.domain;

import java.util.HashSet;
import java.util.List;

/** Parallel BM25/kNN candidates and timing diagnostics; fusion is a separate policy. */
public record KnowledgeHybridSearchResult(List<KnowledgeSearchHit> keywordHits,
        List<KnowledgeSearchHit> semanticHits, long keywordTotal, long semanticTotal,
        long keywordMillis, long semanticMillis, long totalMillis, Degradation degradation) {
    public KnowledgeHybridSearchResult {
        if (keywordHits == null || semanticHits == null || keywordHits.size() > 10
                || semanticHits.size() > 10 || keywordTotal < keywordHits.size()
                || semanticTotal < semanticHits.size() || keywordMillis < 0 || semanticMillis < 0
                || totalMillis < 0) {
            throw new IllegalArgumentException("Knowledge hybrid search result is invalid.");
        }
        keywordHits = List.copyOf(keywordHits);
        semanticHits = List.copyOf(semanticHits);
    }

    public int candidateCount() {
        var ids = new HashSet<String>();
        keywordHits.forEach(hit -> ids.add(hit.chunkId()));
        semanticHits.forEach(hit -> ids.add(hit.chunkId()));
        return ids.size();
    }

    public enum Degradation {
        EMBEDDING_UNAVAILABLE,
        EMBEDDING_QUOTA_EXHAUSTED,
        EMBEDDING_DIMENSION_MISMATCH
    }
}
