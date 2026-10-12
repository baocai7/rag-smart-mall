package com.example.smartmall.search.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Deterministic reciprocal-rank fusion for BM25 and vector candidate lists. */
public final class HybridSearchRanker {

    public static final int DEFAULT_RRF_K = 60;

    private HybridSearchRanker() {
    }

    public static List<FusedHit> fuse(List<RankedHit> bm25, List<RankedHit> knn,
            int rrfK, int limit) {
        if (rrfK < 1 || limit < 1 || limit > 100) {
            throw new IllegalArgumentException("rrfK must be positive and limit must be 1..100.");
        }
        List<RankedHit> first = validateAndCopy(bm25, "BM25");
        List<RankedHit> second = validateAndCopy(knn, "kNN");
        java.util.Map<String, Accumulator> accumulators = new java.util.HashMap<>();
        add(accumulators, first, rrfK, "BM25");
        add(accumulators, second, rrfK, "KNN");
        return accumulators.values().stream()
                .map(Accumulator::toHit)
                .sorted(Comparator.comparingDouble(FusedHit::rrfScore).reversed()
                        .thenComparing(FusedHit::documentId))
                .limit(limit)
                .toList();
    }

    private static List<RankedHit> validateAndCopy(List<RankedHit> hits, String source) {
        if (hits == null) {
            throw new IllegalArgumentException(source + " hits must not be null.");
        }
        Set<String> ids = new HashSet<>();
        List<RankedHit> copy = new ArrayList<>(hits.size());
        for (RankedHit hit : hits) {
            if (hit == null || hit.documentId() == null || hit.documentId().isBlank()
                    || !Double.isFinite(hit.score())) {
                throw new IllegalArgumentException(source + " hit is invalid.");
            }
            if (!ids.add(hit.documentId())) {
                throw new IllegalArgumentException(source + " contains duplicate document IDs.");
            }
            copy.add(hit);
        }
        return List.copyOf(copy);
    }

    private static void add(java.util.Map<String, Accumulator> accumulators,
            List<RankedHit> hits, int rrfK, String retriever) {
        for (int index = 0; index < hits.size(); index++) {
            RankedHit hit = hits.get(index);
            Accumulator accumulator = accumulators.computeIfAbsent(hit.documentId(),
                    ignored -> new Accumulator(hit.documentId()));
            accumulator.add(1.0 / (rrfK + index + 1), retriever, index + 1, hit.score());
        }
    }

    public record RankedHit(String documentId, double score) {
    }

    public record FusedHit(String documentId, double rrfScore,
            List<Contribution> contributions) {
        public FusedHit {
            contributions = List.copyOf(contributions);
        }
    }

    public record Contribution(String retriever, int rank, double sourceScore) {
    }

    private static final class Accumulator {
        private final String documentId;
        private double score;
        private final List<Contribution> contributions = new ArrayList<>();

        private Accumulator(String documentId) {
            this.documentId = documentId;
        }

        private void add(double contribution, String retriever, int rank, double sourceScore) {
            score += contribution;
            contributions.add(new Contribution(retriever, rank, sourceScore));
        }

        private FusedHit toHit() {
            return new FusedHit(documentId, score, contributions);
        }
    }
}
