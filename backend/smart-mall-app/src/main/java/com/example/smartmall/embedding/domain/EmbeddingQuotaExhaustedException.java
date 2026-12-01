package com.example.smartmall.embedding.domain;

/** Stable quota signal; provider response bodies and credentials are never retained. */
// 把供应商额度耗尽转换成稳定业务异常，不携带原始响应或认证信息。
public final class EmbeddingQuotaExhaustedException extends IllegalStateException {

    // 固定异常序列化版本，保持同类异常的序列化标识稳定。
    private static final long serialVersionUID = 1L;

    // 构造固定且已脱敏的额度不足异常。
    public EmbeddingQuotaExhaustedException() {
        // 使用统一额度错误标识，调用方无需解析供应商响应。
        super("MODEL_QUOTA_EXHAUSTED: Embedding provider quota is unavailable.");
    }

    // 提供可供上层识别的固定业务错误码。
    public String errorCode() {
        // 返回额度耗尽标识，以便停止无效重试。
        return "MODEL_QUOTA_EXHAUSTED";
    }
}
