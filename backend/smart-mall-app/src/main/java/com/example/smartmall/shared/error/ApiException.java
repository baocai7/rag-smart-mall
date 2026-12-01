// 声明 com.example.smartmall.shared.error 包，归属统一错误定义。
package com.example.smartmall.shared.error;

// 引入 Objects，用于集合、空值包装或通用工具。
import java.util.Objects;

// 携带统一业务错误码的运行时异常，由 Web 层转换为响应。
public class ApiException extends RuntimeException {

    // 初始化serialVersionUID（long），保存当前对象需要的状态。
    private static final long serialVersionUID = 1L;

    // 保存业务错误码（ErrorCode）；由构造器或依赖注入提供。
    private final ErrorCode errorCode;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public ApiException(ErrorCode errorCode, String message) {
        // 通过 `super(message)` 完成当前依赖调用或数据转换。
        super(message);
        // 检查依赖或参数不是 null，避免后续调用出现空指针。
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
    }

    // 读取异常携带的业务错误码。
    public ErrorCode errorCode() {
        // 返回 业务错误码，作为当前方法的处理结果。
        return errorCode;
    }
}
