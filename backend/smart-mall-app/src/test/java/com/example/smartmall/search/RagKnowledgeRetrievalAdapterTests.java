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
                "10", "20", "20:1", 2, 2, projection.contentHash(), projection.content(), 0.9, true, 1);
        when(provisioner.configuredContract()).thenReturn(new KnowledgeSearchIndexContract("knowledge", 1, 3, "ik_smart"));
        when(retrieval.search(any(), any(), any())).thenReturn(result);
        when(evidence.evaluate(result,5,0.72)).thenReturn(new KnowledgeEvidenceService.Decision(
                KnowledgeEvidenceService.DecisionType.ALLOW, List.of(selected), "ok"));
        when(metadata.findActiveByVersionIds(List.of("20"))).thenReturn(Map.of("20",
                new RagKnowledgeSourceMetadataPort.SourceMetadata("10", "20", "Return policy", 4)));
        when(metadata.findActiveChunksByDocumentIds(List.of("20:1"))).thenReturn(Map.of("20:1",
                new RagKnowledgeSourceMetadataPort.ChunkMetadata(30, "20:1", "10", "20", projection.contentHash(), 2, 2)));

        RagKnowledgeRetrievalPort.RetrievalResult actual = new RagKnowledgeRetrievalAdapter(
                provisioner, retrieval, evidence, metadata).retrieve("return", null);

        RagKnowledgeRetrievalPort.Candidate candidate = actual.decision().selected().getFirst();
        assertThat(candidate.sourceTitle()).isEqualTo("Return policy");
        assertThat(candidate.sourceVersion()).isEqualTo(4);
        assertThat(candidate.content()).isEqualTo(projection.content());
        assertThat(candidate.chunkId()).isEqualTo("30");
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
                "10", "20", "20:1", 2, 2, projection.contentHash(), projection.content(), 0.9, true, 1);
        when(provisioner.configuredContract()).thenReturn(new KnowledgeSearchIndexContract("knowledge", 1, 3, "ik_smart"));
        when(retrieval.search(any(), any(), any())).thenReturn(result);
        when(evidence.evaluate(result,5,0.72)).thenReturn(new KnowledgeEvidenceService.Decision(
                KnowledgeEvidenceService.DecisionType.ALLOW, List.of(selected), "ok"));
        when(metadata.findActiveByVersionIds(List.of("20"))).thenReturn(Map.of());

        assertThatThrownBy(() -> new RagKnowledgeRetrievalAdapter(provisioner, retrieval, evidence, metadata)
                .retrieve("return", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("active source metadata");
    }

    private KnowledgeSearchHit hit() {
        String content = "Seven days return policy";
        return new KnowledgeSearchHit("10", "20", "20:1", null, 2, 2, sha256(content), content,
                0.9, KnowledgeSearchRetriever.BM25);
    }

    @Test
    void rejectsMissingOrDifferentChunkProvenanceInsteadOfGuessingDatabaseId() {
        var provisioner = mock(KnowledgeSearchIndexProvisioner.class);
        var retrieval = mock(KnowledgeHybridSearchService.class);
        var evidence = mock(KnowledgeHybridEvidenceService.class);
        var metadata = mock(RagKnowledgeSourceMetadataPort.class);
        var projection = hit();
        var result = new KnowledgeHybridSearchResult(List.of(projection), List.of(), 1, 0, 2, 1, 3, null);
        var selected = new KnowledgeEvidenceService.Candidate("10", "20", "20:1", 2, 2,
                projection.contentHash(), projection.content(), 0.9, true, 1);
        when(provisioner.configuredContract()).thenReturn(new KnowledgeSearchIndexContract("knowledge", 1, 3, "ik_smart"));
        when(retrieval.search(any(), any(), any())).thenReturn(result);
        when(evidence.evaluate(result,5,0.72)).thenReturn(new KnowledgeEvidenceService.Decision(
                KnowledgeEvidenceService.DecisionType.ALLOW, List.of(selected), "ok"));
        when(metadata.findActiveByVersionIds(List.of("20"))).thenReturn(Map.of("20",
                new RagKnowledgeSourceMetadataPort.SourceMetadata("10", "20", "Return policy", 4)));
        var adapter = new RagKnowledgeRetrievalAdapter(provisioner, retrieval, evidence, metadata);
        when(metadata.findActiveChunksByDocumentIds(List.of("20:1"))).thenReturn(Map.of());
        assertThatThrownBy(() -> adapter.retrieve("return", null)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("active chunk registration");
        for (var chunk : List.of(
                new RagKnowledgeSourceMetadataPort.ChunkMetadata(30, "other", "10", "20", projection.contentHash(), 2, 2),
                new RagKnowledgeSourceMetadataPort.ChunkMetadata(30, "20:1", "11", "20", projection.contentHash(), 2, 2),
                new RagKnowledgeSourceMetadataPort.ChunkMetadata(30, "20:1", "10", "21", projection.contentHash(), 2, 2),
                new RagKnowledgeSourceMetadataPort.ChunkMetadata(30, "20:1", "10", "20", "0".repeat(64), 2, 2),
                new RagKnowledgeSourceMetadataPort.ChunkMetadata(30, "20:1", "10", "20", projection.contentHash(), 3, 3))) {
            when(metadata.findActiveChunksByDocumentIds(List.of("20:1"))).thenReturn(Map.of("20:1", chunk));
            assertThatThrownBy(() -> adapter.retrieve("return", null)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("active chunk registration");
        }
    }

    @Test
    void rejectsEsProductBindingThatDiffersFromActiveMysqlSource() {
        var provisioner=mock(KnowledgeSearchIndexProvisioner.class);var retrieval=mock(KnowledgeHybridSearchService.class);
        var evidence=mock(KnowledgeHybridEvidenceService.class);var metadata=mock(RagKnowledgeSourceMetadataPort.class);
        var original=hit();var projection=new KnowledgeSearchHit("10","20","20:1","9",2,2,original.contentHash(),original.content(),.9,KnowledgeSearchRetriever.BM25);
        var result=new KnowledgeHybridSearchResult(List.of(projection),List.of(),1,0,1,1,2,null);
        when(provisioner.configuredContract()).thenReturn(new KnowledgeSearchIndexContract("knowledge",1,3,"ik_smart"));
        when(retrieval.search(any(),any(),any())).thenReturn(result);
        when(evidence.evaluate(result,5,0.72)).thenReturn(new KnowledgeEvidenceService.Decision(KnowledgeEvidenceService.DecisionType.ALLOW,
                List.of(new KnowledgeEvidenceService.Candidate("10","20","20:1",2,2,projection.contentHash(),projection.content(),.9,true,1)),"ok"));
        when(metadata.findActiveChunksByDocumentIds(List.of("20:1"))).thenReturn(Map.of("20:1",new RagKnowledgeSourceMetadataPort.ChunkMetadata(30,"20:1","10","20",projection.contentHash(),2,2)));
        var adapter=new RagKnowledgeRetrievalAdapter(provisioner,retrieval,evidence,metadata);
        for(var source:List.of(new RagKnowledgeSourceMetadataPort.SourceMetadata("10","20","Source",1),new RagKnowledgeSourceMetadataPort.SourceMetadata("10","20","Source",1,"8"))){
            when(metadata.findActiveByVersionIds(List.of("20"))).thenReturn(Map.of("20",source));
            assertThatThrownBy(()->adapter.retrieve("synthetic","9")).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("product binding");
        }
        when(metadata.findActiveByVersionIds(List.of("20"))).thenReturn(Map.of("20",new RagKnowledgeSourceMetadataPort.SourceMetadata("10","20","Source",1,"9")));
        assertThat(adapter.retrieve("synthetic","9").decision().selected().getFirst().productId()).isEqualTo("9");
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
