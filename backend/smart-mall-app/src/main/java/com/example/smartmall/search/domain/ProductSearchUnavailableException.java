package com.example.smartmall.search.domain;

/** Search dependency failure; callers map this to HTTP 503 without falling back to a MySQL scan. */
public class ProductSearchUnavailableException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public ProductSearchUnavailableException() {
        super("Product search is temporarily unavailable.");
    }
}
