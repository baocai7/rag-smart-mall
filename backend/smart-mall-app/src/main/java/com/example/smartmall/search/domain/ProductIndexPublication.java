package com.example.smartmall.search.domain;

import java.util.List;
/** ES boundary; all calls must run outside the database transaction. */
public interface ProductIndexPublication {
    AliasState inspect(ProductRebuildJob job);
    void verifyTarget(ProductRebuildJob job);
    boolean covers(ProductRebuildJob job,List<Requirement> requirements);
    void switchAlias(ProductRebuildJob job);
    enum AliasState { SOURCE,TARGET,CONFLICT }
    record Requirement(long productId,long minimumVersion,Boolean indexable) {
        public Requirement {if(productId<=0||minimumVersion<0||minimumVersion==Long.MAX_VALUE)throw new IllegalArgumentException("Invalid publication requirement.");}
    }
}
