package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.rag.domain.EvidencePolicy;
import java.util.List;
import org.junit.jupiter.api.Test;

class EvidencePolicyTests {

    private static final String HASH = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff";

    @Test
    void allowsOnlyVerifiedActiveEvidenceAboveThreshold() {
        EvidencePolicy.Decision decision = EvidencePolicy.evaluate(List.of(
                candidate("1", 0.69, true), candidate("2", 0.91, true),
                candidate("3", 0.95, false)), 1, 0.70, 8, 500);

        assertThat(decision.type()).isEqualTo(EvidencePolicy.DecisionType.ALLOW);
        assertThat(decision.selected()).extracting(EvidencePolicy.Candidate::chunkId)
                .containsExactly("2:2");
    }

    @Test
    void returnsClarifyWhenActiveEvidenceIsBelowThreshold() {
        EvidencePolicy.Decision decision = EvidencePolicy.evaluate(
                List.of(candidate("1", 0.69, true)), 1, 0.70, 8, 500);

        assertThat(decision.type()).isEqualTo(EvidencePolicy.DecisionType.CLARIFY);
        assertThat(decision.selected()).isEmpty();
    }

    @Test
    void returnsRefusedWhenNoVerifiedActiveEvidenceExists() {
        EvidencePolicy.Decision decision = EvidencePolicy.evaluate(
                List.of(candidate("1", 0.99, false)), 1, 0.70, 8, 500);

        assertThat(decision.type()).isEqualTo(EvidencePolicy.DecisionType.REFUSED);
        assertThat(decision.reason()).contains("verified active");
    }

    @Test
    void limitsQuoteLengthAndInjectedChunkCount() {
        String quote = "甲乙丙丁戊己庚辛壬癸";
        EvidencePolicy.Candidate first = new EvidencePolicy.Candidate(
                "1", "2", "2:1", 1, 1, HASH, quote, 0.9, true);
        EvidencePolicy.Decision decision = EvidencePolicy.evaluate(
                List.of(first, candidate("2", 0.8, true)), 1, 0.70, 1, 4);

        assertThat(decision.selected()).hasSize(1);
        assertThat(decision.selected().getFirst().quote()).hasSize(4);
    }

    @Test
    void rejectsUnsafePolicyParametersAndMalformedCandidates() {
        assertThatThrownBy(() -> EvidencePolicy.evaluate(List.of(), 0, 0.7, 8, 500))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EvidencePolicy.Candidate(
                "1", "2", "2:1", null, null, "bad", "quote", 0.9, true))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static EvidencePolicy.Candidate candidate(String id, double score, boolean verified) {
        return new EvidencePolicy.Candidate("1", "2", "2:" + id, 1, 1, HASH,
                "evidence " + id, score, verified);
    }
}
