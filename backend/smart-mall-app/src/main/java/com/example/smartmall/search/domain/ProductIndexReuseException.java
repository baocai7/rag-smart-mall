// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 定点修复复用源向量失败的固定异常，保留可审计的重建失败码。
public final class ProductIndexReuseException extends RuntimeException {
    // 固定Java异常序列化版本，避免编译器为类结构推导不稳定版本号。
    private static final long serialVersionUID=1L;
    // 保存固定任务失败原因，由当前对象后续步骤读取。
    private final ProductRebuildFailure failure;
    // 构造固定异常，并保存允许公开的失败码，不透传底层依赖请求或异常正文。
    public ProductIndexReuseException(ProductRebuildFailure failure){super(failure.name());
        // 保存固定任务失败原因，供该对象后续业务步骤使用。
        this.failure=failure;}
    // 把内部失败原因转换为可跨模块传播的固定异常或错误枚举。
    public ProductRebuildFailure failure(){return failure;}
}
