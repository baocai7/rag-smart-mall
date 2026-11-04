package com.example.smartmall.search.application;

import com.example.smartmall.rag.application.KnowledgeEvidenceService;
import com.example.smartmall.search.domain.HybridSearchRanker;
import com.example.smartmall.search.domain.KnowledgeHybridSearchResult;
import com.example.smartmall.search.domain.KnowledgeSearchHit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Bridges verified knowledge retrieval to the RAG evidence gate without calling a model. */
@Service
public class KnowledgeHybridEvidenceService {

    private final KnowledgeEvidenceService evidenceService;

    public KnowledgeHybridEvidenceService(KnowledgeEvidenceService evidenceService) {
        this.evidenceService = evidenceService;
    }

    public KnowledgeEvidenceService.Decision evaluate(KnowledgeHybridSearchResult retrieval) {
        return evaluate(retrieval,KnowledgeEvidenceService.DEFAULT_MAX_INJECTED_CHUNKS);
    }

    public KnowledgeEvidenceService.Decision evaluate(KnowledgeHybridSearchResult retrieval,int maxCitations) {
        return evaluate(retrieval,maxCitations,KnowledgeEvidenceService.DEFAULT_MINIMUM_SCORE);
    }

    public KnowledgeEvidenceService.Decision evaluate(KnowledgeHybridSearchResult retrieval,int maxCitations,double minimumScore) {
        if (retrieval == null) {
            throw new IllegalArgumentException("Knowledge retrieval result is required.");
        }
        List<HybridSearchRanker.FusedHit> fused = HybridSearchRanker.fuse(
                ranked(retrieval.keywordHits()), ranked(retrieval.semanticHits()),
                HybridSearchRanker.DEFAULT_RRF_K, 100);
        Map<String, KnowledgeSearchHit> projections = new HashMap<>();
        retrieval.keywordHits().forEach(hit -> projections.put(hit.chunkId(), hit));
        retrieval.semanticHits().forEach(hit -> projections.merge(hit.chunkId(), hit,
                KnowledgeHybridEvidenceService::preferVerifiedProjection));

        List<KnowledgeEvidenceService.Candidate> candidates = fused.stream().map((fusedHit) -> {
            KnowledgeSearchHit hit = projections.get(fusedHit.documentId());
            if (hit == null) {
                throw new IllegalArgumentException("Fused knowledge hit has no projection.");
            }
            double evidenceScore = semanticScore(retrieval.semanticHits(), hit.chunkId());
            return new KnowledgeEvidenceService.Candidate(hit.sourceId(), hit.versionId(), hit.chunkId(),
                    hit.pageFrom(), hit.pageTo(), hit.contentHash(), hit.content(), evidenceScore,
                    true, fused.indexOf(fusedHit) + 1);
        }).toList();
        return evidenceService.evaluate(candidates,KnowledgeEvidenceService.DEFAULT_MINIMUM_EVIDENCE,
                minimumScore,maxCitations,KnowledgeEvidenceService.DEFAULT_MAX_QUOTE_LENGTH);
    }

    private static KnowledgeSearchHit preferVerifiedProjection(KnowledgeSearchHit first,
            KnowledgeSearchHit second) {
        if (!sameProjection(first, second)) {
            throw new IllegalArgumentException("Knowledge retrievers returned conflicting projections.");
        }
        return second.retriever().name().equals("KNN") ? second : first;
    }

    private static boolean sameProjection(KnowledgeSearchHit first, KnowledgeSearchHit second) {
        return first.sourceId().equals(second.sourceId())
                && first.versionId().equals(second.versionId())
                && java.util.Objects.equals(first.productId(), second.productId())
                && java.util.Objects.equals(first.pageFrom(), second.pageFrom())
                && java.util.Objects.equals(first.pageTo(), second.pageTo())
                && first.contentHash().equals(second.contentHash())
                && first.content().equals(second.content());
    }

    private static double semanticScore(List<KnowledgeSearchHit> semanticHits, String chunkId) {
        return semanticHits.stream().filter(hit -> hit.chunkId().equals(chunkId))
                .mapToDouble(KnowledgeSearchHit::score).filter(score -> score >= 0 && score <= 1)
                // ES cosine kNN returns (1 + cosine) / 2. Evidence uses nonnegative cosine, not _score.
                .map(score -> Math.max(0.0d,2.0d*score-1.0d))
                .findFirst().orElse(0.0d);
    }

    private static List<HybridSearchRanker.RankedHit> ranked(List<KnowledgeSearchHit> hits) {
        return hits.stream().map(hit -> new HybridSearchRanker.RankedHit(hit.chunkId(), hit.score())).toList();
    }
}
