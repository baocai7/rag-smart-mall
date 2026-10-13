package com.example.smartmall.search.domain;

import java.util.List;

/** Application diagnostics, not a public wire DTO. Totals describe the bounded fusion window. */
public record HybridProductSearchResult(List<Hit> items, int candidateTotal, long bm25Total,
        int page, int pageSize, Mode mode, Degradation degradation,
        long keywordMillis, long semanticMillis, long totalMillis) {
    public HybridProductSearchResult {
        items = List.copyOf(items);
        if (candidateTotal < 0 || candidateTotal > ProductSearchQuery.VECTOR_CANDIDATE_WINDOW
                || bm25Total < 0 || page < 1 || pageSize < 1 || pageSize > 100 || items.size() > pageSize
                || mode == null || (mode == Mode.HYBRID) != (degradation == null)
                || keywordMillis < 0 || semanticMillis < 0 || totalMillis < 0) {
            throw new IllegalArgumentException("Hybrid search result is invalid.");
        }
    }

    public boolean totalIsExact() { return false; }

    public boolean hasNext() { return (long) page * pageSize < candidateTotal; }

    public enum Mode { HYBRID, BM25_FALLBACK }

    public enum Degradation { EMBEDDING_UNAVAILABLE, EMBEDDING_QUOTA_EXHAUSTED, EMBEDDING_DIMENSION_MISMATCH }

    public record Hit(ProductSearchHit product, double rrfScore,
            List<HybridSearchRanker.Contribution> contributions) {
        public Hit {
            if (product == null || !Double.isFinite(rrfScore) || rrfScore <= 0) {
                throw new IllegalArgumentException("Fused product hit is invalid.");
            }
            contributions = List.copyOf(contributions);
        }
    }
}
