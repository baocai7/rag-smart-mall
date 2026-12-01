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
// 引入 AccessDeniedException，用于Spring 框架组件与集成接口。
import org.springframework.security.access.AccessDeniedException;
// 引入 AccessDeniedHandler，用于Spring 框架组件与集成接口。
import org.springframework.security.web.access.AccessDeniedHandler;
// 引入 Component，用于Spring 框架组件与集成接口。
import org.springframework.stereotype.Component;

// 将当前类型注册为 Spring 管理的组件。
@Component
// 把 Spring Security 的权限拒绝转换为项目统一错误响应。
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    // 保存统一错误响应写入器（ApiErrorWriter）；由构造器或依赖注入提供。
    private final ApiErrorWriter errorWriter;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public RestAccessDeniedHandler(ApiErrorWriter errorWriter) {
        // 保存统一错误响应写入器，供当前对象后续方法使用。
        this.errorWriter = errorWriter;
    }

    // 实现或覆盖父类型约定的方法，签名由编译器检查。
    @Override
    // 将当前安全异常转换为统一错误响应。
    public void handle(
            // 接收HTTP请求参数（HttpServletRequest），供当前方法处理。
            HttpServletRequest request,
            // 接收HTTP响应参数（HttpServletResponse），供当前方法处理。
            HttpServletResponse response,
            // 接收accessDeniedException参数（AccessDeniedException），供当前方法处理。
            AccessDeniedException accessDeniedException) throws IOException {
        // 通过 `errorWriter.write(response, ErrorCode.ACCESS_DENIED, "Access is denied.")` 完成当前依赖调用或数据转换。
        errorWriter.write(response, ErrorCode.ACCESS_DENIED, "Access is denied.");
    }
}
