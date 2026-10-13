package com.example.smartmall.search.domain;

/** Bounded admission control for the anonymous product-search endpoint. */
public interface PublicSearchRateLimiter {
    void checkAllowed(String clientAddress);
}
