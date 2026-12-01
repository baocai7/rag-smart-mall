// 声明共享 API 契约包，集中定义各模块共用的响应、路径和 SSE 数据结构。
package com.example.smartmall.shared.api;

// 引入 TraceContext，用于项目内模块类型。
import com.example.smartmall.shared.trace.TraceContext;
// 引入 OffsetDateTime，用于时间表示与可替换时钟。
import java.time.OffsetDateTime;
// 引入 ZoneOffset，用于时间表示与可替换时钟。
import java.time.ZoneOffset;

// 统一成功响应的业务码、消息、数据及追踪号结构。
public record ApiResponse<T>(
        // 定义记录字段 code（业务错误码），类型为 String。
        String code,
        // 定义记录字段 message（消息），类型为 String。
        String message,
        // 定义记录字段 data（响应数据），类型为 T。
        T data,
        // 定义记录字段 traceId（请求追踪号），类型为 String。
        String traceId,
        // 定义记录字段 timestamp（时间戳），类型为 OffsetDateTime。
        OffsetDateTime timestamp) {

    // 定义记录字段 SUCCESS_CODE（SUCCESS_CODE），类型为 String。
    public static final String SUCCESS_CODE = "0";
    // 定义记录字段 SUCCESS_MESSAGE（SUCCESS_MESSAGE），类型为 String。
    public static final String SUCCESS_MESSAGE = "success";

    // 构造成功响应，并附带当前 MDC 追踪号；没有追踪号时使用约定缺省值。
    public static <T> ApiResponse<T> ok(T data) {
        // 创建并返回 ApiResponse<> 结果，字段值由当前表达式给出。
        return new ApiResponse<>(
                // 将 SUCCESS_CODE 作为当前调用的后续参数传入。
                SUCCESS_CODE,
                // 将 SUCCESS_MESSAGE 作为当前调用的后续参数传入。
                SUCCESS_MESSAGE,
                // 将 响应数据 作为当前调用的后续参数传入。
                data,
                // 通过 `TraceContext.currentTraceId().orElse(TraceContext.UNAVAILABLE),` 完成当前依赖调用或数据转换。
                TraceContext.currentTraceId().orElse(TraceContext.UNAVAILABLE),
                // 通过 `OffsetDateTime.now(ZoneOffset.UTC))` 完成当前依赖调用或数据转换。
                OffsetDateTime.now(ZoneOffset.UTC));
    }
}
