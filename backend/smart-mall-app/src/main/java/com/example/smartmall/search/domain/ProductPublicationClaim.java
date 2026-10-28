package com.example.smartmall.search.domain;

import java.util.Objects;
public record ProductPublicationClaim(ProductRebuildJob job,long publishedBy,String owner,String token) {
    public ProductPublicationClaim {Objects.requireNonNull(job);if(publishedBy<=0||owner==null||owner.isBlank()||token==null||token.isBlank())throw new IllegalArgumentException("Invalid publication claim.");}
}
