package com.example.smartmall.search.domain;
import java.util.UUID;
public record ProductCleanupCommand(UUID requestId,long sourceJobId,String physicalIndex,String indexUuid,String candidateFingerprint,String confirmation){
    public ProductCleanupCommand{
        if(requestId==null||sourceJobId<=0||physicalIndex==null||physicalIndex.length()>255||!physicalIndex.matches("[a-z0-9][a-z0-9_-]*_product_v[1-9][0-9]*")
                ||indexUuid==null||!indexUuid.matches("[A-Za-z0-9_-]{1,128}")||candidateFingerprint==null||!candidateFingerprint.matches("[a-f0-9]{64}")||!"DELETE_INDEX".equals(confirmation))throw new IllegalArgumentException("Invalid confirmed product index deletion.");
    }
}
