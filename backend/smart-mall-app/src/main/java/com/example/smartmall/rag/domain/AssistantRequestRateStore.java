package com.example.smartmall.rag.domain;

public interface AssistantRequestRateStore {
    void consume(String identityFingerprint, int limit);
}
