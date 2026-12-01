// 声明 com.example.smartmall.bootstrap.web 包，归属Web 错误响应适配。
package com.example.smartmall.bootstrap.web;

// 引入 ErrorCode，用于项目内模块类型。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 HttpStatus，用于Spring 框架组件与集成接口。
import org.springframework.http.HttpStatus;
// 引入 Component，用于Spring 框架组件与集成接口。
import org.springframework.stereotype.Component;

// 将当前类型注册为 Spring 管理的组件。
@Component
// 将统一业务错误码映射到 HTTP 状态，供过滤器与 MVC 异常处理共用。
public class ErrorHttpStatusMapper {

    // 根据业务错误分类返回对应 HTTP 状态。
    public HttpStatus status(ErrorCode errorCode) {
        // 返回 `switch (errorCode) { case VALIDATION_FAILED, REQUEST_NOT_READABLE -> yield HttpStatus.BAD_REQUEST; case UNAUT…`，作为当前方法的处理结果。
        return switch (errorCode) {
            // 匹配 VALIDATION_FAILED, REQUEST_NOT_READABLE 这一组枚举值，并采用对应分支结果。
            case VALIDATION_FAILED, REQUEST_NOT_READABLE -> HttpStatus.BAD_REQUEST;
            // 匹配 UNAUTHORIZED 这一组枚举值，并采用对应分支结果。
            case UNAUTHORIZED -> HttpStatus.UNAUTHORIZED;
            // 匹配 ACCESS_DENIED 这一组枚举值，并采用对应分支结果。
            case ACCESS_DENIED -> HttpStatus.FORBIDDEN;
            // 匹配 RESOURCE_NOT_FOUND 这一组枚举值，并采用对应分支结果。
            case RESOURCE_NOT_FOUND -> HttpStatus.NOT_FOUND;
            // 匹配 STATE_CONFLICT 这一组枚举值，并采用对应分支结果。
            case STATE_CONFLICT -> HttpStatus.CONFLICT;
            // 匹配 BUSINESS_RULE_VIOLATION 这一组枚举值，并采用对应分支结果。
            case BUSINESS_RULE_VIOLATION -> HttpStatus.UNPROCESSABLE_ENTITY;
            // 匹配 RATE_LIMITED 这一组枚举值，并采用对应分支结果。
            case RATE_LIMITED -> HttpStatus.TOO_MANY_REQUESTS;
            // 匹配 DEPENDENCY_UNAVAILABLE 这一组枚举值，并采用对应分支结果。
            case DEPENDENCY_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            // 匹配 INTERNAL_ERROR 这一组枚举值，并采用对应分支结果。
            case INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }
}
