// 声明 com.example.smartmall.bootstrap.observability 包，归属请求观测与追踪。
package com.example.smartmall.bootstrap.observability;

// 引入 TraceContext，用于项目内模块类型。
import com.example.smartmall.shared.trace.TraceContext;
// 引入 TraceIdGenerator，用于项目内模块类型。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 FilterChain，用于HTTP 过滤器与响应接口。
import jakarta.servlet.FilterChain;
// 引入 ServletException，用于HTTP 过滤器与响应接口。
import jakarta.servlet.ServletException;
// 引入 HttpServletRequest，用于HTTP 过滤器与响应接口。
import jakarta.servlet.http.HttpServletRequest;
// 引入 HttpServletResponse，用于HTTP 过滤器与响应接口。
import jakarta.servlet.http.HttpServletResponse;
// 引入 IOException，用于输入输出及异常处理。
import java.io.IOException;
// 引入 Locale，用于集合、空值包装或通用工具。
import java.util.Locale;
// 引入 Pattern，用于集合、空值包装或通用工具。
import java.util.regex.Pattern;
// 引入 MDC，用于当前实现所需的第三方类型。
import org.slf4j.MDC;
// 引入 Ordered，用于Spring 框架组件与集成接口。
import org.springframework.core.Ordered;
// 引入 Order，用于Spring 框架组件与集成接口。
import org.springframework.core.annotation.Order;
// 引入 Component，用于Spring 框架组件与集成接口。
import org.springframework.stereotype.Component;
// 引入 OncePerRequestFilter，用于Spring 框架组件与集成接口。
import org.springframework.web.filter.OncePerRequestFilter;

// 将当前类型注册为 Spring 管理的组件。
@Component
// 使用 Order 元数据，按注解参数配置当前类型、方法或字段。
@Order(Ordered.HIGHEST_PRECEDENCE)
// 为每个 HTTP 请求解析或生成追踪号，将其放入日志 MDC 和响应头，并在请求结束后清理当前线程上下文。
public class TraceIdFilter extends OncePerRequestFilter {

    // 定义 VALID_TRACE_ID 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final Pattern VALID_TRACE_ID =
            // 通过 `Pattern.compile("^[0-9A-HJKMNP-TV-Z]{26}$")` 完成当前依赖调用或数据转换。
            Pattern.compile("^[0-9A-HJKMNP-TV-Z]{26}$");

    // 保存追踪号生成器（TraceIdGenerator）；由构造器或依赖注入提供。
    private final TraceIdGenerator traceIdGenerator;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public TraceIdFilter(TraceIdGenerator traceIdGenerator) {
        // 保存追踪号生成器，供当前对象后续方法使用。
        this.traceIdGenerator = traceIdGenerator;
    }

    // 实现或覆盖父类型约定的方法，签名由编译器检查。
    @Override
    // 解析或生成追踪号，写入当前线程 MDC 和响应头；过滤链结束后始终移除 MDC，防止线程复用污染。
    protected void doFilterInternal(
            // 接收HTTP请求参数（HttpServletRequest），供当前方法处理。
            HttpServletRequest request,
            // 接收HTTP响应参数（HttpServletResponse），供当前方法处理。
            HttpServletResponse response,
            // 接收过滤器链参数（FilterChain），供当前方法处理。
            FilterChain filterChain) throws ServletException, IOException {
        // 从 HTTP 请求头读取请求追踪号。
        String traceId = resolveTraceId(request.getHeader(TraceContext.HEADER_NAME));
        // 将请求追踪号写入当前线程的日志上下文。
        MDC.put(TraceContext.MDC_KEY, traceId);
        // 设置 HTTP 响应头：response.setHeader(TraceContext.HEADER_NAME, traceId)。
        response.setHeader(TraceContext.HEADER_NAME, traceId);
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 将通过当前检查的请求交给后续过滤器或控制器处理。
            filterChain.doFilter(request, response);
        // 无论正常返回还是抛出异常，都执行此处的资源或线程上下文清理。
        } finally {
            // 清除当前请求的日志追踪信息，避免线程复用时串入下一请求。
            MDC.remove(TraceContext.MDC_KEY);
        }
    }

    // 校验传入追踪号的格式；缺失或无效时生成新的追踪号。
    private String resolveTraceId(String candidate) {
        // 根据 candidate未提供 决定是否执行此分支。
        if (candidate == null) {
            // 返回 `traceIdGenerator.next()`，作为当前方法的处理结果。
            return traceIdGenerator.next();
        }
        // 计算规范化值（String）：`candidate.trim().toUpperCase(Locale.ROOT)`。
        String normalized = candidate.trim().toUpperCase(Locale.ROOT);
        // 返回 `VALID_TRACE_ID.matcher(normalized).matches() ? normalized : traceIdGenerator.next()`，作为当前方法的处理结果。
        return VALID_TRACE_ID.matcher(normalized).matches()
                // 按前一条件选择当前备选值，作为条件表达式的结果。
                ? normalized
                // 通过 `: traceIdGenerator.next()` 完成当前依赖调用或数据转换。
                : traceIdGenerator.next();
    }
}
