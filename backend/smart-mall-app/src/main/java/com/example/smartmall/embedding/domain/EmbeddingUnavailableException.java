package com.example.smartmall.embedding.domain;

/** A transient provider failure after the per-request retry budget has been exhausted. */
// 标记短暂向量服务失败且本次请求已用完重试机会。
public class EmbeddingUnavailableException extends IllegalStateException {
    // 固定异常序列化版本，保持同类异常的序列化标识稳定。
    private static final long serialVersionUID = 1L;

    // 构造不暴露网络诊断细节的依赖不可用异常。
    public EmbeddingUnavailableException() {
        // 返回固定的暂时不可用说明，避免外泄供应商响应。
        super("Embedding provider is temporarily unavailable.");
    }
}
