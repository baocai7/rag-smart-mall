package com.example.smartmall.search.application;

import com.example.smartmall.rag.application.RagKnowledgeRetrievalPort;
import com.example.smartmall.rag.application.KnowledgeEvidenceService;
import com.example.smartmall.search.domain.KnowledgeHybridSearchQuery;
import com.example.smartmall.search.domain.KnowledgeSearchHit;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Keeps search index contracts behind the RAG application port. */
@Service
public class RagKnowledgeRetrievalAdapter implements RagKnowledgeRetrievalPort {

    private final KnowledgeSearchIndexProvisioner provisioner;
    private final KnowledgeHybridSearchService retrieval;
    private final KnowledgeHybridEvidenceService evidence;

    public RagKnowledgeRetrievalAdapter(KnowledgeSearchIndexProvisioner provisioner,
            KnowledgeHybridSearchService retrieval, KnowledgeHybridEvidenceService evidence) {
        this.provisioner = provisioner;
        this.retrieval = retrieval;
        this.evidence = evidence;
    }

    @Override
    public RetrievalResult retrieve(String text, String productId) {
        var result = retrieval.search(provisioner.configuredContract(),
                new KnowledgeHybridSearchQuery(text, null, productId));
        var decision = evidence.evaluate(result);
        Map<String, KnowledgeSearchHit> projections = new HashMap<>();
        result.keywordHits().forEach(hit -> projections.put(hit.chunkId(), hit));
        result.semanticHits().forEach(hit -> projections.putIfAbsent(hit.chunkId(), hit));
        return new RetrievalResult(result.candidateCount(), result.totalMillis(), new Decision(
                DecisionType.valueOf(decision.type().name()), decision.selected().stream()
                        .map(candidate -> toPortCandidate(candidate, projections.get(candidate.chunkId())))
                        .toList(), decision.reason()));
    }

    private Candidate toPortCandidate(KnowledgeEvidenceService.Candidate candidate,
            KnowledgeSearchHit projection) {
        if (projection == null) {
            throw new IllegalArgumentException("Selected knowledge evidence has no content projection.");
        }
        return new Candidate(candidate.sourceId(), candidate.versionId(), candidate.chunkId(),
                candidate.pageFrom(), candidate.pageTo(), candidate.contentHash(), candidate.quote(),
                candidate.score(), candidate.activeAndVerified(), projection.productId(), projection.content());
    }
}
