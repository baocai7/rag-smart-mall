package com.example.smartmall.knowledge.domain;

import java.util.Map;

public final class KnowledgeIndexStagePolicy {

    private static final Map<KnowledgeIndexStage, KnowledgeIndexStage> NEXT = Map.of(
            KnowledgeIndexStage.PENDING, KnowledgeIndexStage.PARSE,
            KnowledgeIndexStage.PARSE, KnowledgeIndexStage.SPLIT,
            KnowledgeIndexStage.SPLIT, KnowledgeIndexStage.EMBED,
            KnowledgeIndexStage.EMBED, KnowledgeIndexStage.WRITE_ES,
            KnowledgeIndexStage.WRITE_ES, KnowledgeIndexStage.VERIFY,
            KnowledgeIndexStage.VERIFY, KnowledgeIndexStage.SWITCH_ALIAS,
            KnowledgeIndexStage.SWITCH_ALIAS, KnowledgeIndexStage.DONE);

    private KnowledgeIndexStagePolicy() {
    }

    public static KnowledgeIndexStage advance(KnowledgeIndexStage current,
            KnowledgeIndexStage requested) {
        if (current == null || requested == null || NEXT.get(current) != requested) {
            throw new KnowledgeIndexStageException(
                    "Knowledge index job must advance one stage at a time.");
        }
        return requested;
    }

    public static boolean activationEligible(KnowledgeIndexStage stage,
            boolean verificationPassed) {
        return stage == KnowledgeIndexStage.DONE && verificationPassed;
    }
}
