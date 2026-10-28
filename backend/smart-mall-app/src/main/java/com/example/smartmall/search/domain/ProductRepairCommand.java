package com.example.smartmall.search.domain;

import java.util.UUID;
/** The model budget covers the selected product; maxProducts bounds the generation copy/scan. */
public record ProductRepairCommand(UUID requestId,long productId,int expectedActiveGeneration,String expectedContractFingerprint,
        int maxProducts,int maxEmbeddingCalls,String confirmation) {
    public ProductRepairCommand {
        if(requestId==null||productId<=0||expectedActiveGeneration<1||expectedContractFingerprint==null
                ||!expectedContractFingerprint.matches("[0-9a-f]{64}")||maxProducts<1||maxProducts>10000
                ||maxEmbeddingCalls<1||maxEmbeddingCalls>4||!"REPAIR".equals(confirmation))throw new IllegalArgumentException("Invalid confirmed product repair.");
    }
}
