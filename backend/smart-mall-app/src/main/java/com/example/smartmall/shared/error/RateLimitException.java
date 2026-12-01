// 声明 com.example.smartmall.shared.error 包，归属统一错误定义。
package com.example.smartmall.shared.error;

// 携带请求限流后的等待秒数，供响应层生成 Retry-After。
public final class RateLimitException extends ApiException {

    // 初始化serialVersionUID（long），保存当前对象需要的状态。
    private static final long serialVersionUID = 1L;

    // 保存retryAfterSeconds（long）；由构造器或依赖注入提供。
    private final long retryAfterSeconds;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public RateLimitException(long retryAfterSeconds) {
        // 通过 `super(ErrorCode.RATE_LIMITED, "Too many requests. Try again later.")` 完成当前依赖调用或数据转换。
        super(ErrorCode.RATE_LIMITED, "Too many requests. Try again later.");
        // 保存retryAfterSeconds，供当前对象后续方法使用。
        this.retryAfterSeconds = Math.max(1, retryAfterSeconds);
    }

    // 读取限流后的建议等待秒数。
    public long retryAfterSeconds() {
        // 返回 retryAfterSeconds，作为当前方法的处理结果。
        return retryAfterSeconds;
    }
}
