package com.example.smartmall.rag.domain;

/** Revision fences both concurrent updates and stale work crossing a reset/expiry. */
public record GuideStateSnapshot(String revision, int guideRound, GuideSlots guideSlots, boolean initialized) {
    public GuideStateSnapshot {
        if (guideSlots==null || guideRound<0 || guideRound>5 || initialized!=(revision!=null)
                || revision!=null && !revision.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
                || !initialized && (guideRound!=0 || !guideSlots.equals(GuideSlots.empty()))) {
            throw new IllegalArgumentException("Invalid guide state snapshot.");
        }
    }
    public static GuideStateSnapshot missing() { return new GuideStateSnapshot(null,0,GuideSlots.empty(),false); }
}
