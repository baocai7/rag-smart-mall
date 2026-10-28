package com.example.smartmall.search.domain;

/** Read-only observations. Implementations must never create, delete or change aliases. */
public interface ProductIndexInventory {
    int readGeneration(ProductSearchIndexContract configured);
    Observation inspect(ProductSearchIndexContract index);
    record Observation(boolean present,String indexUuid,boolean hasAliases){
        public Observation{
            if(present&&(indexUuid==null||!indexUuid.matches("[A-Za-z0-9_-]{1,128}"))||!present&&(indexUuid!=null||hasAliases))
                throw new IllegalArgumentException("Invalid product index inventory observation.");
        }
    }
}
