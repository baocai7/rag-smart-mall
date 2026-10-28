package com.example.smartmall.search.domain;
/** Irreversible operation for an exact known index incarnation, never a wildcard or alias. */
public interface ProductIndexRemoval {
    Result remove(ProductSearchIndexContract index,String expectedUuid);
    enum Result{DELETE_CONFIRMED,ABSENT_CONFIRMED}
    final class Protected extends RuntimeException{
        private static final long serialVersionUID=1L;
        public Protected(){super("INDEX_IDENTITY_OR_ALIAS_CHANGED");}
    }
}
