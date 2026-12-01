// 声明 com.example.smartmall.shared.error 包，归属统一错误定义。
package com.example.smartmall.shared.error;

// 引入 TraceContext，用于项目内模块类型。
import com.example.smartmall.shared.trace.TraceContext;
// 引入 OffsetDateTime，用于时间表示与可替换时钟。
import java.time.OffsetDateTime;
// 引入 ZoneOffset，用于时间表示与可替换时钟。
import java.time.ZoneOffset;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;

// 统一错误响应结构，包含业务码、消息、字段错误和当前追踪号。
public record ApiErrorResponse(
        // 定义记录字段 code（业务错误码），类型为 String。
        String code,
        // 定义记录字段 message（消息），类型为 String。
        String message,
        // 定义记录字段 fieldErrors（fieldErrors），类型为 List<FieldViolation>。
        List<FieldViolation> fieldErrors,
        // 定义记录字段 traceId（请求追踪号），类型为 String。
        String traceId,
        // 定义记录字段 timestamp（时间戳），类型为 OffsetDateTime。
        OffsetDateTime timestamp) {

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public ApiErrorResponse {
        // 把 `fieldErrors == null ? List.of() : List.copyOf(fieldErrors)` 保存到fieldErrors。
        fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
    }

    // 把业务错误信息转换为统一响应，并附带当前追踪号。
    public static ApiErrorResponse of(ErrorCode errorCode, String message) {
        // 返回 `of(errorCode, message, List.of())`，作为当前方法的处理结果。
        return of(errorCode, message, List.of());
    }

    // 把业务错误信息转换为统一响应，并附带当前追踪号。
    public static ApiErrorResponse of(
            // 接收业务错误码参数（ErrorCode），供当前方法处理。
            ErrorCode errorCode,
            // 接收消息参数（String），供当前方法处理。
            String message,
            // 接收fieldErrors参数（List<FieldViolation>），供当前方法处理。
            List<FieldViolation> fieldErrors) {
        // 创建并返回 ApiErrorResponse 结果，字段值由当前表达式给出。
        return new ApiErrorResponse(
                // 读取业务错误码，用于当前调用的参数或返回值。
                errorCode.code(),
                // 将 消息 作为当前调用的后续参数传入。
                message,
                // 将 fieldErrors 作为当前调用的后续参数传入。
                fieldErrors,
                // 通过 `TraceContext.currentTraceId().orElse(TraceContext.UNAVAILABLE),` 完成当前依赖调用或数据转换。
                TraceContext.currentTraceId().orElse(TraceContext.UNAVAILABLE),
                // 通过 `OffsetDateTime.now(ZoneOffset.UTC))` 完成当前依赖调用或数据转换。
                OffsetDateTime.now(ZoneOffset.UTC));
    }
}
