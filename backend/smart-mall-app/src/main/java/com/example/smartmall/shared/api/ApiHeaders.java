// 声明共享 API 契约包，集中定义各模块共用的响应、路径和 SSE 数据结构。
package com.example.smartmall.shared.api;

// 集中定义幂等请求、幂等重放和 CSRF 令牌使用的 HTTP 头名称。
public final class ApiHeaders {

    // 定义 IDEMPOTENCY_KEY 常量，供当前实现统一引用；具体取值见初始化表达式。
    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    // 定义 IDEMPOTENT_REPLAYED 常量，供当前实现统一引用；具体取值见初始化表达式。
    public static final String IDEMPOTENT_REPLAYED = "Idempotent-Replayed";
    // 定义 CSRF_TOKEN 常量，供当前实现统一引用；具体取值见初始化表达式。
    public static final String CSRF_TOKEN = "X-CSRF-Token";

    // 限制直接构造；该类型仅通过静态常量或静态方法使用。
    private ApiHeaders() {
    }
}
