package com.example.smartmall.search.domain;

import java.math.BigDecimal;
import java.util.List;

/** Redacted, append-only public search telemetry; never contains vectors or provider payloads. */
public record PublicProductSearchTelemetry(
        String queryFingerprint,
        Filters filters,
        List<SnapshotItem> snapshot,
        Outcome outcome,
        long total,
        int returnedCount,
        boolean totalIsExact,
        boolean indexStale,
        String actualMode,
        String degradationReason,
        String readAlias,
        int latencyMs,
        String traceId) {
    public PublicProductSearchTelemetry {
        if (!validFingerprint(queryFingerprint) || filters == null || outcome == null
                || total < 0 || returnedCount < 0 || returnedCount > 100 || latencyMs < 0
                || traceId == null || !traceId.matches("[0-9A-HJKMNP-TV-Z]{26}")) {
            throw new IllegalArgumentException("Search telemetry is invalid.");
        }
        snapshot = snapshot == null ? List.of() : List.copyOf(snapshot);
        if (snapshot.size() > 20 || (outcome == Outcome.SEARCH_UNAVAILABLE && !snapshot.isEmpty())) {
            throw new IllegalArgumentException("Search telemetry snapshot exceeds its bounds.");
        }
    }

    public enum Outcome { SUCCESS, NO_RESULTS, DEGRADED, INDEX_STALE, SEARCH_UNAVAILABLE }
    public enum ScoreType { BM25, RRF }

    public record Filters(String categoryId, String brandFingerprint, BigDecimal minPrice,
            BigDecimal maxPrice, boolean onlyInStock, ProductSearchSort sort, int page, int size,
            boolean requestedHybrid) {
        public Filters {
            if (brandFingerprint != null && !validFingerprint(brandFingerprint)) {
                throw new IllegalArgumentException("Brand telemetry requires a fingerprint.");
            }
        }
    }

    public record SnapshotItem(String productId, int rank, double score, ScoreType scoreType,
            String channel, long productVersion) {
        public SnapshotItem {
            if (productId == null || !productId.matches("[1-9][0-9]{0,18}") || rank < 1
                    || !Double.isFinite(score) || scoreType == null || productVersion < 0
                    || !List.of("BM25", "HYBRID", "BM25_FALLBACK").contains(channel)) {
                throw new IllegalArgumentException("Search telemetry snapshot is invalid.");
            }
        }
    }

    private static boolean validFingerprint(String value) {
        return value != null && value.matches("hmac:v1:[0-9a-f]{64}");
    }
}
