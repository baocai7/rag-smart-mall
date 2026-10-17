package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.rag.application.KnowledgeEvidenceService;
import java.util.List;
import org.junit.jupiter.api.Test;

class KnowledgeEvidenceServiceTests {

    private static final String HASH = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff";

    private final KnowledgeEvidenceService service = new KnowledgeEvidenceService();

    @Test
    void gatesDeterministicRrfTopFiveUsingCalibratedSemanticScore() {
        var result = service.evaluate(List.of(
                candidate("1", 0.93, 1), candidate("2", 0.71, 2), candidate("3", 0.88, 3),
                candidate("4", 0.70, 4), candidate("5", 0.69, 5), candidate("6", 0.99, 6)));

        assertThat(result.type()).isEqualTo(KnowledgeEvidenceService.DecisionType.ALLOW);
        assertThat(result.selected()).extracting(KnowledgeEvidenceService.Candidate::chunkId)
                .containsExactly("1", "3");
        assertThat(result.selected().getFirst().rrfRank()).isEqualTo(1);
    }

    @Test
    void reportsClarifyWhenTopWindowHasOnlyLowEvidence() {
        var result = service.evaluate(List.of(candidate("1", 0.71, 1), candidate("2", 0.70, 2)));

        assertThat(result.type()).isEqualTo(KnowledgeEvidenceService.DecisionType.CLARIFY);
        assertThat(result.selected()).isEmpty();
    }

    @Test
    void rejectsNonContiguousOrDuplicateRrfRanks() {
        assertThatThrownBy(() -> service.evaluate(List.of(candidate("1", 0.9, 2))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("contiguous");
        assertThatThrownBy(() -> service.evaluate(List.of(candidate("1", 0.9, 1),
                candidate("1", 0.8, 2))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("unique");
    }

    private static KnowledgeEvidenceService.Candidate candidate(String id, double score, int rank) {
        return new KnowledgeEvidenceService.Candidate("10", "20", id, 1, 1, HASH,
                "证据 " + id, score, true, rank);
    }
}
