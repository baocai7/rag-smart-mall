package com.example.smartmall.search.domain;

/** Explicit publication of the reviewed job, never an arbitrary index name. */
public record ProductRebuildPublishCommand(int sourceGeneration,int targetGeneration,String contractFingerprint,String confirmation) {
    public ProductRebuildPublishCommand {
        if(sourceGeneration<1||targetGeneration<=sourceGeneration||contractFingerprint==null
                ||!contractFingerprint.matches("[0-9a-f]{64}")||!"PUBLISH".equals(confirmation))
            throw new IllegalArgumentException("Invalid product rebuild publication confirmation.");
    }
}
