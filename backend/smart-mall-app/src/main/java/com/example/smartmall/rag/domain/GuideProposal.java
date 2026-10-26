package com.example.smartmall.rag.domain;

/** Server-owned confirmation data. Never contains raw messages, owner credentials or provider output. */
public record GuideProposal(String token, String expectedRevision, GuideSlots slots, String catalogFingerprint,
        Long promptVersionId, Integer promptVersion, GuideStateSnapshot appliedState,
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL) String proposalSource) {
    public GuideProposal(String token,String expectedRevision,GuideSlots slots,String catalogFingerprint,long promptVersionId,int promptVersion,GuideStateSnapshot appliedState){
        this(token,expectedRevision,slots,catalogFingerprint,Long.valueOf(promptVersionId),Integer.valueOf(promptVersion),appliedState,null);
    }
    public GuideProposal {
        if (!uuid(token) || !uuid(expectedRevision) || slots == null || catalogFingerprint == null
                || !catalogFingerprint.matches("[0-9a-f]{64}")
                || proposalSource==null && (promptVersionId==null || promptVersionId<=0 || promptVersion==null || promptVersion<=0)
                || proposalSource!=null && (!proposalSource.equals("EXPLICIT_SLOT_EDIT") || promptVersionId!=null || promptVersion!=null)
                || appliedState != null && (!appliedState.initialized() || !slots.equals(appliedState.guideSlots()))) {
            throw new IllegalArgumentException("Invalid guide proposal.");
        }
    }
    public String source(){return proposalSource==null?"MODEL_SLOT_EXTRACTION":proposalSource;}
    public static boolean uuid(String value) { return value != null && value.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"); }
}
