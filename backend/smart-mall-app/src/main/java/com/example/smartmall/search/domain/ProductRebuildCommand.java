package com.example.smartmall.search.domain;

import java.util.UUID;
public record ProductRebuildCommand(UUID requestId,int expectedActiveGeneration,String expectedContractFingerprint,
        int maxProducts,int maxEmbeddingCalls,String confirmation) {
    public ProductRebuildCommand {
        if(requestId==null || expectedActiveGeneration<1 || expectedContractFingerprint==null || !expectedContractFingerprint.matches("[0-9a-f]{64}")
                || maxProducts<1 || maxProducts>10000 || maxEmbeddingCalls<1 || maxEmbeddingCalls>40000 || !"REBUILD".equals(confirmation))throw new IllegalArgumentException("Invalid confirmed rebuild request.");
    }
}
