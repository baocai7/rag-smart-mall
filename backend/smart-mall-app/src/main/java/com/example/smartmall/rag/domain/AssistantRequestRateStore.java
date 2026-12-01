package com.example.smartmall.rag.domain;

// 抽象单个身份的请求次数消耗，具体计数和限流原子性由存储实现保障。
public interface AssistantRequestRateStore {
    // 对 identityFingerprint 指定的身份消耗一次请求额度，limit 是允许的计数上限。
    void consume(String identityFingerprint, int limit);
}
