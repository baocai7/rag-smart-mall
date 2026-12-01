// 声明统一的刷新会话无效错误所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;

// 统一的刷新会话无效错误：编排业务校验、授权检查与依赖调用。
public final class InvalidSessionException extends ApiException {

    // 取得1L，保存为serialVersionUID供后续使用。
    private static final long serialVersionUID = 1L;
    // 约定 MESSAGE：对外返回的统一错误提示，避免暴露底层细节。
    private static final String MESSAGE = "Session is invalid or expired.";

    // 通过构造器接收统一的刷新会话无效错误所需依赖，并保存供后续业务调用。
    public InvalidSessionException() {
        // 向异常父类传递统一错误码与提示，使 API 错误处理保持一致。
        super(ErrorCode.UNAUTHORIZED, MESSAGE);
    }
}
