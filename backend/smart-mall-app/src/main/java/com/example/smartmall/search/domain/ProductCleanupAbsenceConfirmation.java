package com.example.smartmall.search.domain;
/** Observation-only confirmation about the originally authorized UUID, never new deletion permission. */
public record ProductCleanupAbsenceConfirmation(String physicalIndex,String indexUuid,String observedIndexUuid,String observationFingerprint,String confirmation){
    public ProductCleanupAbsenceConfirmation{
        if(physicalIndex==null||physicalIndex.length()>255||!physicalIndex.matches("[a-z0-9][a-z0-9_-]*_product_v[1-9][0-9]*")||indexUuid==null||!indexUuid.matches("[A-Za-z0-9_-]{1,128}")
                ||observedIndexUuid!=null&&!observedIndexUuid.matches("[A-Za-z0-9_-]{1,128}")||observationFingerprint==null||!observationFingerprint.matches("[a-f0-9]{64}")||!"CONFIRM_ORIGINAL_ABSENT".equals(confirmation))throw new IllegalArgumentException("Invalid original-UUID absence confirmation.");
    }
}
