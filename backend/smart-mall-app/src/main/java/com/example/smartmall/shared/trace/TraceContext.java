// 声明 com.example.smartmall.shared.trace 包，归属请求追踪工具。
package com.example.smartmall.shared.trace;

// 引入 Optional，用于集合、空值包装或通用工具。
import java.util.Optional;
// 引入 MDC，用于当前实现所需的第三方类型。
import org.slf4j.MDC;

// 统一追踪号的 MDC 键、HTTP 头和缺省值，并提供当前线程追踪号读取方法。
public final class TraceContext {

    // 定义 MDC_KEY 常量，供当前实现统一引用；具体取值见初始化表达式。
    public static final String MDC_KEY = "traceId";
    // 定义 HEADER_NAME 常量，供当前实现统一引用；具体取值见初始化表达式。
    public static final String HEADER_NAME = "X-Trace-Id";
    // 定义 UNAVAILABLE 常量，供当前实现统一引用；具体取值见初始化表达式。
    public static final String UNAVAILABLE = "unavailable";

    // 限制直接构造；该类型仅通过静态常量或静态方法使用。
    private TraceContext() {
    }

    // 读取当前线程 MDC 中的追踪号，并使用 Optional 表示不存在的情况。
    public static Optional<String> currentTraceId() {
        // 返回 `Optional.ofNullable(MDC.get(MDC_KEY))`，作为当前方法的处理结果。
        return Optional.ofNullable(MDC.get(MDC_KEY));
    }
}
