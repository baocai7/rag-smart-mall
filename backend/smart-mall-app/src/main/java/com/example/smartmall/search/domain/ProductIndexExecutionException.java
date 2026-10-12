package com.example.smartmall.search.domain;

/** Sanitized execution failure; never chains provider/transport exception messages. */
public final class ProductIndexExecutionException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final ProductIndexFailure failure;

    public ProductIndexExecutionException(ProductIndexFailure failure) {
        super("Product indexing failed: " + failure.name());
        this.failure = failure;
    }

    public ProductIndexFailure failure() {
        return failure;
    }
}
