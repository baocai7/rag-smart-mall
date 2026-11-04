package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.rag.application.KnowledgeEvidenceService;
import com.example.smartmall.search.application.KnowledgeHybridEvidenceService;
import com.example.smartmall.search.domain.KnowledgeHybridSearchResult;
import com.example.smartmall.search.domain.KnowledgeIndexDocument;
import com.example.smartmall.search.domain.KnowledgeSearchHit;
import com.example.smartmall.search.domain.KnowledgeSearchRetriever;
import java.util.List;
import org.junit.jupiter.api.Test;

class KnowledgeHybridEvidenceServiceTests {

    private final KnowledgeHybridEvidenceService service =
            new KnowledgeHybridEvidenceService(new KnowledgeEvidenceService());

    @Test
    void fusesKnowledgeCandidatesAndUsesKnnScoreForEvidence() {
        var result = service.evaluate(new KnowledgeHybridSearchResult(
                List.of(hit("1", 5.0, KnowledgeSearchRetriever.BM25),
                        hit("2", 4.0, KnowledgeSearchRetriever.BM25)),
                List.of(hit("2", 0.91, KnowledgeSearchRetriever.KNN),
                        hit("1", 0.88, KnowledgeSearchRetriever.KNN)),
                2, 2, 1, 1, 1, null));

        assertThat(result.type()).isEqualTo(KnowledgeEvidenceService.DecisionType.ALLOW);
        assertThat(result.selected()).extracting(KnowledgeEvidenceService.Candidate::chunkId)
                .containsExactly("2", "1");
        assertThat(result.selected().getFirst().score()).isCloseTo(0.82,org.assertj.core.data.Offset.offset(1e-12));
    }

    @Test
    void refusesConflictingDocumentProjectionsAcrossRetrievers() {
        KnowledgeSearchHit keyword = hit("1", 5.0, KnowledgeSearchRetriever.BM25);
        KnowledgeSearchHit semantic = new KnowledgeSearchHit("10", "20", "1", "99", 1, 1,
                KnowledgeIndexDocument.sha256("不同正文"), "不同正文", 0.9, KnowledgeSearchRetriever.KNN);
        var retrieval = new KnowledgeHybridSearchResult(List.of(keyword), List.of(semantic),
                1, 1, 1, 1, 1, null);

        assertThatThrownBy(() -> service.evaluate(retrieval))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("conflicting");
    }

    private static KnowledgeSearchHit hit(String chunkId, double score, KnowledgeSearchRetriever retriever) {
        String content = "知识 " + chunkId;
        return new KnowledgeSearchHit("10", "20", chunkId, "3", 1, 1,
                KnowledgeIndexDocument.sha256(content), content, score, retriever);
    }
}
