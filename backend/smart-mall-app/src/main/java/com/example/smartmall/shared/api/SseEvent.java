// 声明共享 API 契约包，集中定义各模块共用的响应、路径和 SSE 数据结构。
package com.example.smartmall.shared.api;

// 引入 Objects，用于集合、空值包装或通用工具。
import java.util.Objects;

// 定义 SSE 事件的标识、类型、追踪号、递增序号和事件负载，并校验必要字段。
public record SseEvent<T>(
        // 定义记录字段 id（id），类型为 String。
        String id,
        // 定义记录字段 type（type），类型为 String。
        String type,
        // 定义记录字段 sequence（sequence），类型为 long。
        long sequence,
        // 定义记录字段 traceId（请求追踪号），类型为 String。
        String traceId,
        // 定义记录字段 data（响应数据），类型为 T。
        T data) {

    // 构造当前对象时校验参数边界，并按实现保存或复制字段。
    public SseEvent {
        // 校验必填文本；具体参数见本行。
        requireText(id, "id");
        // 校验必填文本；具体参数见本行。
        requireText(type, "type");
        // 校验必填文本；具体参数见本行。
        requireText(traceId, "traceId");
        // 检查 `sequence < 0`；条件满足时拒绝当前输入或状态。
        if (sequence < 0) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalArgumentException("sequence must be non-negative");
        }
        // 检查依赖或参数不是 null，避免后续调用出现空指针。
        Objects.requireNonNull(data, "data must not be null");
    }

    // 检查字符串是否具有有效文本，具体失败处理见当前方法实现。
    private static void requireText(String value, String field) {
        // 检查 value == null || value是空白文本；条件满足时拒绝当前输入或状态。
        if (value == null || value.isBlank()) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }
}
