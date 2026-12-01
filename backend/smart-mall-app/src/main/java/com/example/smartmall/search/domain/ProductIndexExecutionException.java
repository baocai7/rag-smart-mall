// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

/** Sanitized execution failure; never chains provider/transport exception messages. */
// 携带固定索引执行错误码的异常，避免将模型或传输层异常内容写入任务记录。
public final class ProductIndexExecutionException extends RuntimeException {
    // 固定Java异常序列化版本，避免编译器为类结构推导不稳定版本号。
    private static final long serialVersionUID = 1L;
    // 保存固定任务失败原因，由当前对象后续步骤读取。
    private final ProductIndexFailure failure;

    // 构造固定异常，并保存允许公开的失败码，不透传底层依赖请求或异常正文。
    public ProductIndexExecutionException(ProductIndexFailure failure) {
        // 使用固定的安全异常说明初始化父类，不关联底层请求正文或敏感异常链。
        super("Product indexing failed: " + failure.name());
        // 保存固定任务失败原因，供该对象后续业务步骤使用。
        this.failure = failure;
    }

    // 把内部失败原因转换为可跨模块传播的固定异常或错误枚举。
    public ProductIndexFailure failure() {
        // 返回固定任务失败原因。
        return failure;
    }
}
