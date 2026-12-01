// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

/** Search dependency failure; callers map this to HTTP 503 without falling back to a MySQL scan. */
// 商品搜索不可用的固定异常，公开接口据此返回503而非假装零结果。
public class ProductSearchUnavailableException extends RuntimeException {
    // 固定Java异常序列化版本，避免编译器为类结构推导不稳定版本号。
    private static final long serialVersionUID = 1L;

    // 构造固定异常，并保存允许公开的失败码，不透传底层依赖请求或异常正文。
    public ProductSearchUnavailableException() {
        // 使用固定商品搜索不可用说明，HTTP入口据此映射503。
        super("Product search is temporarily unavailable.");
    }
}
