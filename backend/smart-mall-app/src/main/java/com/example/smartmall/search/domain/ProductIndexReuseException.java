package com.example.smartmall.search.domain;

public final class ProductIndexReuseException extends RuntimeException {
    private static final long serialVersionUID=1L;
    private final ProductRebuildFailure failure;
    public ProductIndexReuseException(ProductRebuildFailure failure){super(failure.name());this.failure=failure;}
    public ProductRebuildFailure failure(){return failure;}
}
