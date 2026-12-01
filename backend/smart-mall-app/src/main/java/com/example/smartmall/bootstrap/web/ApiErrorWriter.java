// 声明 com.example.smartmall.bootstrap.web 包，归属Web 错误响应适配。
package com.example.smartmall.bootstrap.web;

// 引入 ApiErrorResponse，用于项目内模块类型。
import com.example.smartmall.shared.error.ApiErrorResponse;
// 引入 ErrorCode，用于项目内模块类型。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 ObjectMapper，用于JSON 序列化与读取。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 HttpServletResponse，用于HTTP 过滤器与响应接口。
import jakarta.servlet.http.HttpServletResponse;
// 引入 IOException，用于输入输出及异常处理。
import java.io.IOException;
// 引入 StandardCharsets，用于字节编码与文件路径处理。
import java.nio.charset.StandardCharsets;
// 引入 MediaType，用于Spring 框架组件与集成接口。
import org.springframework.http.MediaType;
// 引入 Component，用于Spring 框架组件与集成接口。
import org.springframework.stereotype.Component;

// 将当前类型注册为 Spring 管理的组件。
@Component
// 向 Servlet 响应写入统一 JSON 错误，包括业务码对应的 HTTP 状态、缓存策略和必要的重试头。
public class ApiErrorWriter {

    // 保存JSON序列化器（ObjectMapper）；由构造器或依赖注入提供。
    private final ObjectMapper objectMapper;
    // 保存业务错误HTTP状态映射器（ErrorHttpStatusMapper）；由构造器或依赖注入提供。
    private final ErrorHttpStatusMapper statusMapper;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public ApiErrorWriter(ObjectMapper objectMapper, ErrorHttpStatusMapper statusMapper) {
        // 保存JSON序列化器，供当前对象后续方法使用。
        this.objectMapper = objectMapper;
        // 保存业务错误HTTP状态映射器，供当前对象后续方法使用。
        this.statusMapper = statusMapper;
    }

    // 将统一错误结构写入 Servlet 响应，并设置对应 HTTP 状态及响应头。
    public void write(HttpServletResponse response, ErrorCode errorCode, String message)
            // 将 `throws IOException {` 作为当前调用的后续参数传入。
            throws IOException {
        // 设置 HTTP 响应状态，使传输层状态与错误分类一致。
        response.setStatus(statusMapper.status(errorCode).value());
        // 设置响应字符编码，保证 JSON 中文等字符正确输出。
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        // 声明响应体的媒体类型，供客户端正确解析内容。
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        // 使用 JSON 序列化器把统一响应结构写入输出流。
        objectMapper.writeValue(
                // 通过 `response.getOutputStream(),` 完成当前依赖调用或数据转换。
                response.getOutputStream(),
                // 通过 `ApiErrorResponse.of(errorCode, message))` 完成当前依赖调用或数据转换。
                ApiErrorResponse.of(errorCode, message));
    }
}
