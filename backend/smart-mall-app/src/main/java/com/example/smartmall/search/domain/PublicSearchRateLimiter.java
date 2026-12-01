// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

/** Bounded admission control for the anonymous product-search endpoint. */
// 匿名商品搜索的客户端准入限流端口。
public interface PublicSearchRateLimiter {
    // 以客户端地址指纹参与固定窗口限流，超限抛出带等待秒数的错误。
    void checkAllowed(String clientAddress);
}
