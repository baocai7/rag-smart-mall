package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.smartmall.rag.application.KnowledgeEvidenceService;
import com.example.smartmall.rag.application.RagKnowledgeRetrievalPort;
import com.example.smartmall.rag.application.RagKnowledgeSourceMetadataPort;
import com.example.smartmall.search.application.KnowledgeHybridEvidenceService;
import com.example.smartmall.search.application.KnowledgeHybridSearchService;
import com.example.smartmall.search.application.RagKnowledgeRetrievalAdapter;
import com.example.smartmall.search.domain.KnowledgeHybridSearchResult;
import com.example.smartmall.search.domain.KnowledgeSearchHit;
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
import com.example.smartmall.search.domain.KnowledgeSearchRetriever;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RagKnowledgeRetrievalAdapterTests {

    @Test
    void carriesActiveSourceTitleAndVersionIntoRagCandidate() {
        KnowledgeSearchIndexProvisioner provisioner = mock(KnowledgeSearchIndexProvisioner.class);
        KnowledgeHybridSearchService retrieval = mock(KnowledgeHybridSearchService.class);
        KnowledgeHybridEvidenceService evidence = mock(KnowledgeHybridEvidenceService.class);
        RagKnowledgeSourceMetadataPort metadata = mock(RagKnowledgeSourceMetadataPort.class);
        KnowledgeSearchHit projection = hit();
        KnowledgeHybridSearchResult result = new KnowledgeHybridSearchResult(
                List.of(projection), List.of(), 1, 0, 2, 1, 3, null);
        KnowledgeEvidenceService.Candidate selected = new KnowledgeEvidenceService.Candidate(
                "10", "20", "30", 2, 2, projection.contentHash(), projection.content(), 0.9, true, 1);
        when(provisioner.configuredContract()).thenReturn(new KnowledgeSearchIndexContract("knowledge", 1, 3, "ik_smart"));
        when(retrieval.search(any(), any())).thenReturn(result);
        when(evidence.evaluate(result)).thenReturn(new KnowledgeEvidenceService.Decision(
                KnowledgeEvidenceService.DecisionType.ALLOW, List.of(selected), "ok"));
        when(metadata.findActiveByVersionIds(List.of("20"))).thenReturn(Map.of("20",
                new RagKnowledgeSourceMetadataPort.SourceMetadata("10", "20", "Return policy", 4)));

        RagKnowledgeRetrievalPort.RetrievalResult actual = new RagKnowledgeRetrievalAdapter(
                provisioner, retrieval, evidence, metadata).retrieve("return", null);

        RagKnowledgeRetrievalPort.Candidate candidate = actual.decision().selected().getFirst();
        assertThat(candidate.sourceTitle()).isEqualTo("Return policy");
        assertThat(candidate.sourceVersion()).isEqualTo(4);
        assertThat(candidate.content()).isEqualTo(projection.content());
    }

    @Test
    void failsClosedWhenActiveSourceMetadataIsMissing() {
        KnowledgeSearchIndexProvisioner provisioner = mock(KnowledgeSearchIndexProvisioner.class);
        KnowledgeHybridSearchService retrieval = mock(KnowledgeHybridSearchService.class);
        KnowledgeHybridEvidenceService evidence = mock(KnowledgeHybridEvidenceService.class);
        RagKnowledgeSourceMetadataPort metadata = mock(RagKnowledgeSourceMetadataPort.class);
        KnowledgeSearchHit projection = hit();
        KnowledgeHybridSearchResult result = new KnowledgeHybridSearchResult(
                List.of(projection), List.of(), 1, 0, 2, 1, 3, null);
        KnowledgeEvidenceService.Candidate selected = new KnowledgeEvidenceService.Candidate(
                "10", "20", "30", 2, 2, projection.contentHash(), projection.content(), 0.9, true, 1);
        when(provisioner.configuredContract()).thenReturn(new KnowledgeSearchIndexContract("knowledge", 1, 3, "ik_smart"));
        when(retrieval.search(any(), any())).thenReturn(result);
        when(evidence.evaluate(result)).thenReturn(new KnowledgeEvidenceService.Decision(
                KnowledgeEvidenceService.DecisionType.ALLOW, List.of(selected), "ok"));
        when(metadata.findActiveByVersionIds(List.of("20"))).thenReturn(Map.of());

        assertThatThrownBy(() -> new RagKnowledgeRetrievalAdapter(provisioner, retrieval, evidence, metadata)
                .retrieve("return", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("active source metadata");
    }

    private KnowledgeSearchHit hit() {
        String content = "Seven days return policy";
        return new KnowledgeSearchHit("10", "20", "30", null, 2, 2, sha256(content), content,
                0.9, KnowledgeSearchRetriever.BM25);
    }

    private String sha256(String content) {
        try {
            return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new AssertionError(exception);
        }
    }
}
