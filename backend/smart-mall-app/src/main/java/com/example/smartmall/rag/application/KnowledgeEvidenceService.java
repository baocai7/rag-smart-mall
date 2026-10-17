package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.EvidencePolicy;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Applies the RAG evidence gate to an already RRF-ranked candidate window.
 * Retrieval and model calls stay outside this service.
 */
@Service
public class KnowledgeEvidenceService {

    public static final int DEFAULT_MINIMUM_EVIDENCE = 1;
    public static final double DEFAULT_MINIMUM_SCORE = 0.72d;
    public static final int DEFAULT_MAX_INJECTED_CHUNKS = 5;
    public static final int DEFAULT_MAX_QUOTE_LENGTH = 500;

    public Decision evaluate(List<Candidate> rrfCandidates) {
        return evaluate(rrfCandidates, DEFAULT_MINIMUM_EVIDENCE, DEFAULT_MINIMUM_SCORE,
                DEFAULT_MAX_INJECTED_CHUNKS, DEFAULT_MAX_QUOTE_LENGTH);
    }

    /**
     * The caller must provide candidates in deterministic RRF order. The RRF window is
     * truncated before score gating, so low-ranked chunks cannot displace the top five.
     */
    public Decision evaluate(List<Candidate> rrfCandidates, int minimumEvidence,
            double minimumScore, int maxInjectedChunks, int maxQuoteLength) {
        if (rrfCandidates == null) {
            throw new IllegalArgumentException("RRF candidates must not be null.");
        }
        validateRrfOrder(rrfCandidates);
        if (maxInjectedChunks < 1 || maxInjectedChunks > EvidencePolicy.DEFAULT_MAX_INJECTED_CHUNKS) {
            throw new IllegalArgumentException("maxInjectedChunks must be between 1 and 8.");
        }
        List<Candidate> window = rrfCandidates.stream().limit(maxInjectedChunks).toList();
        java.util.Map<String, Integer> rrfRanks = window.stream()
                .collect(java.util.stream.Collectors.toMap(Candidate::chunkId, Candidate::rrfRank));
        EvidencePolicy.Decision decision = EvidencePolicy.evaluate(
                window.stream().map(Candidate::toPolicyCandidate).toList(), minimumEvidence,
                minimumScore, maxInjectedChunks, maxQuoteLength);
        return new Decision(DecisionType.valueOf(decision.type().name()), decision.selected().stream()
                .map(candidate -> fromPolicyCandidate(candidate,
                        rrfRanks.getOrDefault(candidate.chunkId(), 1))).toList(), decision.reason());
    }

    private void validateRrfOrder(List<Candidate> candidates) {
        Set<String> chunkIds = new HashSet<>();
        int expectedRank = 1;
        for (Candidate candidate : candidates) {
            if (candidate == null || candidate.rrfRank() != expectedRank
                    || !chunkIds.add(candidate.chunkId())) {
                throw new IllegalArgumentException(
                        "RRF candidates must have unique, contiguous ranks starting at 1.");
            }
            expectedRank++;
        }
    }

    private Candidate fromPolicyCandidate(EvidencePolicy.Candidate candidate, int rrfRank) {
        return new Candidate(candidate.sourceId(), candidate.versionId(), candidate.chunkId(),
                candidate.pageFrom(), candidate.pageTo(), candidate.contentHash(), candidate.quote(),
                candidate.score(), candidate.activeAndVerified(), rrfRank);
    }

    public enum DecisionType { ALLOW, CLARIFY, REFUSED }

    public record Decision(DecisionType type, List<Candidate> selected, String reason) {
        public Decision {
            if (type == null || selected == null) {
                throw new IllegalArgumentException("Evidence decision is invalid.");
            }
            selected = List.copyOf(selected);
        }
    }

    /** Score is a calibrated cosine value in [0,1]; BM25 must not be used as a cosine score. */
    public record Candidate(String sourceId, String versionId, String chunkId,
            Integer pageFrom, Integer pageTo, String contentHash, String quote,
            double score, boolean activeAndVerified, int rrfRank) {
        public Candidate {
            if (sourceId == null || versionId == null || chunkId == null || contentHash == null
                    || quote == null || !Double.isFinite(score) || score < 0 || score > 1
                    || rrfRank < 1) {
                throw new IllegalArgumentException("Evidence candidate is invalid.");
            }
        }

        private EvidencePolicy.Candidate toPolicyCandidate() {
            return new EvidencePolicy.Candidate(sourceId, versionId, chunkId, pageFrom, pageTo,
                    contentHash, quote, score, activeAndVerified);
        }
    }
}
