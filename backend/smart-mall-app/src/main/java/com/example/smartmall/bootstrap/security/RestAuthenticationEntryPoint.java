// 声明 com.example.smartmall.bootstrap.security 包，归属安全配置与认证适配。
package com.example.smartmall.bootstrap.security;

// 引入 ApiErrorWriter，用于项目内模块类型。
import com.example.smartmall.bootstrap.web.ApiErrorWriter;
// 引入 ErrorCode，用于项目内模块类型。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 HttpServletRequest，用于HTTP 过滤器与响应接口。
import jakarta.servlet.http.HttpServletRequest;
// 引入 HttpServletResponse，用于HTTP 过滤器与响应接口。
import jakarta.servlet.http.HttpServletResponse;
// 引入 IOException，用于输入输出及异常处理。
import java.io.IOException;
// 引入 AuthenticationException，用于Spring 框架组件与集成接口。
import org.springframework.security.core.AuthenticationException;
// 引入 AuthenticationEntryPoint，用于Spring 框架组件与集成接口。
import org.springframework.security.web.AuthenticationEntryPoint;
// 引入 Component，用于Spring 框架组件与集成接口。
import org.springframework.stereotype.Component;
// 引入 HttpHeaders，用于Spring 框架组件与集成接口。
import org.springframework.http.HttpHeaders;

// 将当前类型注册为 Spring 管理的组件。
@Component
// 把未认证或认证依赖不可用转换为统一响应，并区分需要登录与暂时无法完成授权。
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    // 保存统一错误响应写入器（ApiErrorWriter）；由构造器或依赖注入提供。
    private final ApiErrorWriter errorWriter;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public RestAuthenticationEntryPoint(ApiErrorWriter errorWriter) {
        // 保存统一错误响应写入器，供当前对象后续方法使用。
        this.errorWriter = errorWriter;
    }

    // 实现或覆盖父类型约定的方法，签名由编译器检查。
    @Override
    // 将当前安全异常转换为统一错误响应。
    public void commence(
            // 接收HTTP请求参数（HttpServletRequest），供当前方法处理。
            HttpServletRequest request,
            // 接收HTTP响应参数（HttpServletResponse），供当前方法处理。
            HttpServletResponse response,
            // 接收authenticationException参数（AuthenticationException），供当前方法处理。
            AuthenticationException authenticationException) throws IOException {
        // 根据 `authenticationException instanceof AuthorizationDependencyUnavailableException` 决定是否执行此分支。
        if (authenticationException instanceof AuthorizationDependencyUnavailableException) {
            // 设置 HTTP 响应头：response.setHeader(HttpHeaders.RETRY_AFTER, "1")。
            response.setHeader(HttpHeaders.RETRY_AFTER, "1");
            // 设置 HTTP 响应头：response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store")。
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            // 通过 `errorWriter.write(response, ErrorCode.DEPENDENCY_UNAVAILABLE,` 完成当前依赖调用或数据转换。
            errorWriter.write(response, ErrorCode.DEPENDENCY_UNAVAILABLE,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "Authorization is temporarily unavailable. Please retry shortly.");
            // 当前分支已处理完毕，结束本次方法调用。
            return;
        }
        // 通过 `errorWriter.write(response, ErrorCode.UNAUTHORIZED, "Authentication is required.")` 完成当前依赖调用或数据转换。
        errorWriter.write(response, ErrorCode.UNAUTHORIZED, "Authentication is required.");
    }
}
