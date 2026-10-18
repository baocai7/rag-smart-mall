package com.example.smartmall.search.application;

import com.example.smartmall.rag.application.RagKnowledgeRetrievalPort;
import com.example.smartmall.search.domain.KnowledgeHybridSearchQuery;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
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
        return new RetrievalResult(result.candidateCount(), result.totalMillis(), new Decision(
                DecisionType.valueOf(decision.type().name()), decision.selected().stream()
                        .map(candidate -> new Candidate(candidate.sourceId(), candidate.versionId(),
                                candidate.chunkId(), candidate.pageFrom(), candidate.pageTo(),
                                candidate.contentHash(), candidate.quote(), candidate.score(),
                                candidate.activeAndVerified())).toList(), decision.reason()));
    }
}
