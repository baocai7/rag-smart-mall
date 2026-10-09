package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
import com.example.smartmall.knowledge.domain.KnowledgeIndexStageException;
import com.example.smartmall.knowledge.domain.KnowledgeIndexStagePolicy;
import org.junit.jupiter.api.Test;

class KnowledgeIndexStagePolicyTests {

    @Test
    void advancesOnlyThroughThePersistedPipelineOrder() {
        KnowledgeIndexStage current = KnowledgeIndexStage.PENDING;
        for (KnowledgeIndexStage next : KnowledgeIndexStage.values()) {
            if (next == KnowledgeIndexStage.PENDING) {
                continue;
            }
            current = KnowledgeIndexStagePolicy.advance(current, next);
        }
        assertThat(current).isEqualTo(KnowledgeIndexStage.DONE);
    }

    @Test
    void rejectsSkippedStageAndBackwardMovement() {
        assertThatThrownBy(() -> KnowledgeIndexStagePolicy.advance(
                KnowledgeIndexStage.PARSE, KnowledgeIndexStage.EMBED))
                .isInstanceOf(KnowledgeIndexStageException.class);
        assertThatThrownBy(() -> KnowledgeIndexStagePolicy.advance(
                KnowledgeIndexStage.VERIFY, KnowledgeIndexStage.PARSE))
                .isInstanceOf(KnowledgeIndexStageException.class);
    }

    @Test
    void onlyVerifiedDoneJobsMayActivateKnowledgeVersion() {
        assertThat(KnowledgeIndexStagePolicy.activationEligible(
                KnowledgeIndexStage.VERIFY, true)).isFalse();
        assertThat(KnowledgeIndexStagePolicy.activationEligible(
                KnowledgeIndexStage.DONE, false)).isFalse();
        assertThat(KnowledgeIndexStagePolicy.activationEligible(
                KnowledgeIndexStage.DONE, true)).isTrue();
    }
}
