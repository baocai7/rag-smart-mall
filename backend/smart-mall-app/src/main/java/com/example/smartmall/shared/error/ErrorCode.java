// 声明 com.example.smartmall.shared.error 包，归属统一错误定义。
package com.example.smartmall.shared.error;

// 集中列出对外业务错误码，供接口和异常处理保持一致。
public enum ErrorCode {
    // 定义 VALIDATION_FAILED 常量，供当前实现统一引用；具体取值见初始化表达式。
    VALIDATION_FAILED("ERR-001"),
    // 定义 REQUEST_NOT_READABLE 常量，供当前实现统一引用；具体取值见初始化表达式。
    REQUEST_NOT_READABLE("ERR-002"),
    // 定义 ACCESS_DENIED 常量，供当前实现统一引用；具体取值见初始化表达式。
    ACCESS_DENIED("ERR-003"),
    // 定义 UNAUTHORIZED 常量，供当前实现统一引用；具体取值见初始化表达式。
    UNAUTHORIZED("ERR-004"),
    // 定义 RESOURCE_NOT_FOUND 常量，供当前实现统一引用；具体取值见初始化表达式。
    RESOURCE_NOT_FOUND("ERR-005"),
    // 定义 STATE_CONFLICT 常量，供当前实现统一引用；具体取值见初始化表达式。
    STATE_CONFLICT("ERR-006"),
    // 定义 BUSINESS_RULE_VIOLATION 常量，供当前实现统一引用；具体取值见初始化表达式。
    BUSINESS_RULE_VIOLATION("ERR-007"),
    // 定义 RATE_LIMITED 常量，供当前实现统一引用；具体取值见初始化表达式。
    RATE_LIMITED("ERR-008"),
    // 定义 DEPENDENCY_UNAVAILABLE 常量，供当前实现统一引用；具体取值见初始化表达式。
    DEPENDENCY_UNAVAILABLE("ERR-009"),
    // 定义 INTERNAL_ERROR 常量，供当前实现统一引用；具体取值见初始化表达式。
    INTERNAL_ERROR("ERR-017");

    // 保存业务错误码（String）；由构造器或依赖注入提供。
    private final String code;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    ErrorCode(String code) {
        // 保存业务错误码，供当前对象后续方法使用。
        this.code = code;
    }

    // 读取业务错误码的稳定字符串表示。
    public String code() {
        // 返回 业务错误码，作为当前方法的处理结果。
        return code;
    }

}
