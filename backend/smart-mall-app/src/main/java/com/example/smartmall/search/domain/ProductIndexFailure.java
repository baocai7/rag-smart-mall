// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

/** Only these constant errors are persisted; exception messages may contain sensitive content. */
// 增量索引允许持久化的错误码，并明确哪些故障可以自动重试。
public enum ProductIndexFailure {
    // EMBEDDING_UNAVAILABLE表示模型服务不可用。
    EMBEDDING_UNAVAILABLE(true),
    // INDEX_UNAVAILABLE表示ES索引不可用。
    INDEX_UNAVAILABLE(true),
    // MODEL_QUOTA_EXHAUSTED表示模型余额或配额耗尽。
    MODEL_QUOTA_EXHAUSTED(false),
    // MODEL_DAILY_CALL_LIMIT表示模型当日调用上限耗尽。
    MODEL_DAILY_CALL_LIMIT(false),
    // WORKER_TIMEOUT表示worker超过最长运行时间。
    WORKER_TIMEOUT(true),
    // EMBEDDING_DIMENSION_MISMATCH表示向量与索引维度不一致。
    EMBEDDING_DIMENSION_MISMATCH(false),
    // INVALID_PRODUCT_DOCUMENT表示商品投影无效。
    INVALID_PRODUCT_DOCUMENT(false),
    // LEASE_EXPIRED表示领取租约已到期。
    LEASE_EXPIRED(true);

    // 保存该错误是否允许重试，由当前对象后续步骤读取。
    private final boolean retryable;

    // 声明或传递retryable（该错误是否允许重试），保持调用参数与当前业务范围一致。
    ProductIndexFailure(boolean retryable) {
        // 保存该错误是否允许重试，供该对象后续业务步骤使用。
        this.retryable = retryable;
    }

    // 返回此固定错误码是否允许自动重试。
    public boolean retryable() {
        // 返回该错误是否允许重试。
        return retryable;
    }
}
