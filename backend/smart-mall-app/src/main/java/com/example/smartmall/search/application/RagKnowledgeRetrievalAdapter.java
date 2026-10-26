package com.example.smartmall.search.application;

import com.example.smartmall.rag.application.RagKnowledgeRetrievalPort;
import com.example.smartmall.rag.application.RagKnowledgeSourceMetadataPort;
import com.example.smartmall.rag.application.KnowledgeEvidenceService;
import com.example.smartmall.search.domain.KnowledgeHybridSearchQuery;
import com.example.smartmall.search.domain.KnowledgeSearchHit;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/** Keeps search index contracts behind the RAG application port. */
@Service
public class RagKnowledgeRetrievalAdapter implements RagKnowledgeRetrievalPort {

    private final KnowledgeSearchIndexProvisioner provisioner;
    private final KnowledgeHybridSearchService retrieval;
    private final KnowledgeHybridEvidenceService evidence;
    private final RagKnowledgeSourceMetadataPort sourceMetadata;

    public RagKnowledgeRetrievalAdapter(KnowledgeSearchIndexProvisioner provisioner,
            KnowledgeHybridSearchService retrieval, KnowledgeHybridEvidenceService evidence) {
        this(provisioner, retrieval, evidence, versionIds -> Map.of());
    }

    @Autowired
    public RagKnowledgeRetrievalAdapter(KnowledgeSearchIndexProvisioner provisioner,
            KnowledgeHybridSearchService retrieval, KnowledgeHybridEvidenceService evidence,
            RagKnowledgeSourceMetadataPort sourceMetadata) {
        this.provisioner = provisioner;
        this.retrieval = retrieval;
        this.evidence = evidence;
        this.sourceMetadata = sourceMetadata;
    }

    @Override
    public RetrievalResult retrieve(String text, String productId) {
        var result = retrieval.search(provisioner.configuredContract(),
                new KnowledgeHybridSearchQuery(text, null, productId));
        var decision = evidence.evaluate(result);
        Map<String, RagKnowledgeSourceMetadataPort.SourceMetadata> metadata = sourceMetadata
                .findActiveByVersionIds(decision.selected().stream()
                        .map(KnowledgeEvidenceService.Candidate::versionId).toList());
        Map<String, RagKnowledgeSourceMetadataPort.ChunkMetadata> chunks = sourceMetadata
                .findActiveChunksByDocumentIds(decision.selected().stream()
                        .map(KnowledgeEvidenceService.Candidate::chunkId).toList());
        Map<String, KnowledgeSearchHit> projections = new HashMap<>();
        result.keywordHits().forEach(hit -> projections.put(hit.chunkId(), hit));
        result.semanticHits().forEach(hit -> projections.putIfAbsent(hit.chunkId(), hit));
        return new RetrievalResult(result.candidateCount(), result.totalMillis(), new Decision(
                DecisionType.valueOf(decision.type().name()), decision.selected().stream()
                        .map(candidate -> toPortCandidate(candidate, projections.get(candidate.chunkId()),
                                metadata.get(candidate.versionId()), chunks.get(candidate.chunkId())))
                        .toList(), decision.reason()));
    }

    private Candidate toPortCandidate(KnowledgeEvidenceService.Candidate candidate,
            KnowledgeSearchHit projection, RagKnowledgeSourceMetadataPort.SourceMetadata metadata,
            RagKnowledgeSourceMetadataPort.ChunkMetadata chunk) {
        if (projection == null) {
            throw new IllegalArgumentException("Selected knowledge evidence has no content projection.");
        }
        if (metadata == null) {
            throw new IllegalArgumentException("Selected knowledge evidence has no active source metadata.");
        }
        if (!candidate.sourceId().equals(metadata.sourceId()) || !candidate.versionId().equals(metadata.versionId())) {
            throw new IllegalArgumentException("Selected knowledge evidence source metadata does not match.");
        }
        if (!java.util.Objects.equals(projection.productId(), metadata.productId())) {
            throw new IllegalArgumentException("Selected knowledge evidence product binding does not match MySQL.");
        }
        if (chunk == null || !candidate.chunkId().equals(chunk.documentId())
                || !candidate.sourceId().equals(chunk.sourceId()) || !candidate.versionId().equals(chunk.versionId())
                || !candidate.contentHash().equals(chunk.contentHash())
                || !java.util.Objects.equals(candidate.pageFrom(), chunk.pageFrom())
                || !java.util.Objects.equals(candidate.pageTo(), chunk.pageTo())) {
            throw new IllegalArgumentException("Selected knowledge evidence has no matching active chunk registration.");
        }
        return new Candidate(candidate.sourceId(), candidate.versionId(), Long.toUnsignedString(chunk.chunkId()),
                candidate.pageFrom(), candidate.pageTo(), candidate.contentHash(), candidate.quote(),
                candidate.score(), candidate.activeAndVerified(), projection.productId(), projection.content(),
                metadata.sourceTitle(), metadata.sourceVersion());
    }
}
