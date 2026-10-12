package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.search.domain.HybridSearchRanker;
import java.util.List;
import org.junit.jupiter.api.Test;

class HybridSearchRankerTests {

    @Test
    void promotesDocumentsPresentInBothRetrievers() {
        List<HybridSearchRanker.FusedHit> hits = HybridSearchRanker.fuse(
                List.of(new HybridSearchRanker.RankedHit("a", 4),
                        new HybridSearchRanker.RankedHit("b", 3)),
                List.of(new HybridSearchRanker.RankedHit("b", 0.9),
                        new HybridSearchRanker.RankedHit("c", 0.8)),
                60, 10);

        assertThat(hits).extracting(HybridSearchRanker.FusedHit::documentId)
                .containsExactly("b", "a", "c");
        assertThat(hits.getFirst().contributions()).hasSize(2);
    }

    @Test
    void keepsTieOrderingStableByDocumentId() {
        List<HybridSearchRanker.FusedHit> hits = HybridSearchRanker.fuse(
                List.of(new HybridSearchRanker.RankedHit("z", 1)),
                List.of(new HybridSearchRanker.RankedHit("a", 1)),
                60, 10);

        assertThat(hits).extracting(HybridSearchRanker.FusedHit::documentId)
                .containsExactly("a", "z");
    }

    @Test
    void appliesResultLimitAfterFusion() {
        List<HybridSearchRanker.FusedHit> hits = HybridSearchRanker.fuse(
                List.of(new HybridSearchRanker.RankedHit("a", 1),
                        new HybridSearchRanker.RankedHit("b", 1),
                        new HybridSearchRanker.RankedHit("c", 1)),
                List.of(), 60, 2);

        assertThat(hits).hasSize(2);
    }

    @Test
    void rejectsDuplicateDocumentsWithinOneRetriever() {
        assertThatThrownBy(() -> HybridSearchRanker.fuse(
                List.of(new HybridSearchRanker.RankedHit("a", 1),
                        new HybridSearchRanker.RankedHit("a", 0.5)), List.of(), 60, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("duplicate");
    }

    @Test
    void rejectsNonFiniteScores() {
        assertThatThrownBy(() -> HybridSearchRanker.fuse(
                List.of(new HybridSearchRanker.RankedHit("a", Double.NaN)), List.of(), 60, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("invalid");
    }

    @Test
    void rejectsUnsafeLimits() {
        assertThatThrownBy(() -> HybridSearchRanker.fuse(List.of(), List.of(), 0, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> HybridSearchRanker.fuse(List.of(), List.of(), 60, 101))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
