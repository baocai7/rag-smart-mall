package com.example.smartmall.search.domain;

public record ProductRebuildClaim(ProductRebuildJob job,String owner,String token) {
    public ProductRebuildClaim {if(job==null || owner==null || owner.isBlank() || token==null || token.isBlank())throw new IllegalArgumentException("Invalid rebuild claim.");}
}
