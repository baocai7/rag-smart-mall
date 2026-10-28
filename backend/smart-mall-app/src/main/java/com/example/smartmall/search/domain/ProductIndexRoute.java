package com.example.smartmall.search.domain;

public record ProductIndexRoute(int activeGeneration,int embeddingDimensions,
        Integer buildingGeneration,Long buildingJobId,long revision) {
    public ProductIndexRoute {
        if(activeGeneration<1 || embeddingDimensions<1 || revision<0
                || (buildingGeneration==null)!=(buildingJobId==null)
                || (buildingGeneration!=null && (buildingGeneration<=activeGeneration || buildingJobId<=0))) {
            throw new IllegalArgumentException("Invalid product index route.");
        }
    }
}
