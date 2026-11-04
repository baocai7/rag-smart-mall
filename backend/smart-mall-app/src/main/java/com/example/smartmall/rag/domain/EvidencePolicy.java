package com.example.smartmall.rag.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Pure RAG evidence gate; generation is allowed only after this policy passes. */
public final class EvidencePolicy {

    public static final double DEFAULT_MIN_SCORE = 0.70d;
    public static final int DEFAULT_MAX_INJECTED_CHUNKS = 8;
    public static final int MAX_SUPPORTED_EVIDENCE = 10;
    public static final int DEFAULT_MAX_QUOTE_LENGTH = 500;

    private EvidencePolicy() {
    }

    public static Decision evaluate(List<Candidate> candidates, int minimumEvidence,
            double minimumScore, int maxInjectedChunks, int maxQuoteLength) {
        validateParameters(minimumEvidence, minimumScore, maxInjectedChunks, maxQuoteLength);
        if (candidates == null) {
            throw new IllegalArgumentException("candidates must not be null.");
        }
        List<Candidate> eligible = candidates.stream()
                .filter(Candidate::activeAndVerified)
                .filter(candidate -> candidate.score() >= minimumScore)
                .filter(Candidate::locatable)
                .sorted(Comparator.comparingDouble(Candidate::score).reversed()
                        .thenComparing(Candidate::chunkId))
                .limit(maxInjectedChunks)
                .toList();
        if (eligible.size() >= minimumEvidence) {
            return new Decision(DecisionType.ALLOW, eligible.stream()
                    .map(candidate -> candidate.withQuoteLimit(maxQuoteLength)).toList(), null);
        }
        boolean hadCandidate = candidates.stream().anyMatch(Candidate::activeAndVerified);
        return new Decision(hadCandidate ? DecisionType.CLARIFY : DecisionType.REFUSED,
                List.of(), hadCandidate ? "Evidence does not meet the configured threshold."
                        : "No verified active evidence is available.");
    }

    private static void validateParameters(int minimumEvidence, double minimumScore,
            int maxInjectedChunks, int maxQuoteLength) {
        if (minimumEvidence < 1 || minimumEvidence > MAX_SUPPORTED_EVIDENCE || !Double.isFinite(minimumScore)
                || minimumScore < 0 || minimumScore > 1 || maxInjectedChunks < 1
                || maxInjectedChunks > MAX_SUPPORTED_EVIDENCE || maxQuoteLength < 1 || maxQuoteLength > 2_000) {
            throw new IllegalArgumentException("Evidence policy parameters are outside the allowed range.");
        }
    }

    public enum DecisionType { ALLOW, CLARIFY, REFUSED }

    public record Decision(DecisionType type, List<Candidate> selected, String reason) {
        public Decision {
            selected = List.copyOf(selected);
        }
    }

    public record Candidate(String sourceId, String versionId, String chunkId,
            Integer pageFrom, Integer pageTo, String contentHash, String quote,
            double score, boolean activeAndVerified) {

        public Candidate {
            if (sourceId == null || sourceId.isBlank() || versionId == null || versionId.isBlank()
                    || chunkId == null || chunkId.isBlank() || contentHash == null
                    || !contentHash.matches("[0-9a-fA-F]{64}") || quote == null
                    || quote.isBlank() || !Double.isFinite(score) || score < 0 || score > 1
                    || (pageFrom == null) != (pageTo == null)
                    || (pageFrom != null && (pageFrom < 1 || pageTo < pageFrom))) {
                throw new IllegalArgumentException("Evidence candidate is invalid.");
            }
            contentHash = contentHash.toLowerCase(java.util.Locale.ROOT);
            quote = quote.strip();
        }

        public boolean locatable() {
            return (pageFrom != null && pageTo != null) || !chunkId.isBlank();
        }

        Candidate withQuoteLimit(int maxQuoteLength) {
            String bounded = quote.length() <= maxQuoteLength
                    ? quote : quote.substring(0, maxQuoteLength).stripTrailing();
            return new Candidate(sourceId, versionId, chunkId, pageFrom, pageTo, contentHash,
                    bounded, score, activeAndVerified);
        }
    }
}
