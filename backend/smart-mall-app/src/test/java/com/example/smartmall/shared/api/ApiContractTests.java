// 声明共享 API 契约包，集中定义各模块共用的响应、路径和 SSE 数据结构。
package com.example.smartmall.shared.api;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;
// 静态引入 assertThatThrownBy，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入 TraceContext，用于项目内模块类型。
import com.example.smartmall.shared.trace.TraceContext;
// 引入 Map，用于集合、空值包装或通用工具。
import java.util.Map;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 MDC，用于当前实现所需的第三方类型。
import org.slf4j.MDC;

// 验证 ApiContract 的实现、边界和失败处理；下方用例给出具体场景。
class ApiContractTests {

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证统一成功响应的固定业务码、消息和追踪号。
    void successEnvelopeUsesFrozenCodeMessageAndTrace() {
        // 计算请求追踪号（String）：`"01J00000000000000000000000"`。
        String traceId = "01J00000000000000000000000";
        // 将请求追踪号写入当前线程的日志上下文。
        MDC.put(TraceContext.MDC_KEY, traceId);
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 计算HTTP响应（ApiResponse<Map<String, String>>）：`ApiResponse.ok(Map.of("status", "ready"))`。
            ApiResponse<Map<String, String>> response = ApiResponse.ok(Map.of("status", "ready"));

            // 开始校验实际结果 response.code()).isEqualTo("0")，后续链式断言给出期望。
            assertThat(response.code()).isEqualTo("0");
            // 开始校验实际结果 response.message()).isEqualTo("success")，后续链式断言给出期望。
            assertThat(response.message()).isEqualTo("success");
            // 开始校验实际结果 response.data()).containsEntry("status", "ready")，后续链式断言给出期望。
            assertThat(response.data()).containsEntry("status", "ready");
            // 开始校验实际结果 response.traceId()).isEqualTo(traceId)，后续链式断言给出期望。
            assertThat(response.traceId()).isEqualTo(traceId);
            // 开始校验实际结果 response.timestamp()).isNotNull()，后续链式断言给出期望。
            assertThat(response.timestamp()).isNotNull();
        // 无论正常返回还是抛出异常，都执行此处的资源或线程上下文清理。
        } finally {
            // 清除当前请求的日志追踪信息，避免线程复用时串入下一请求。
            MDC.remove(TraceContext.MDC_KEY);
        }
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证 SSE 事件拒绝非法序号及空白身份字段。
    void sseEnvelopeRejectsInvalidSequenceAndBlankIdentity() {
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> new SseEvent<>("event-1", "token", -1, "trace-1", Map.of()))
                // 断言结果或异常属于指定类型。
                .isInstanceOf(IllegalArgumentException.class)
                // 检查异常消息是否符合当前场景的约定。
                .hasMessageContaining("sequence");
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> new SseEvent<>(" ", "done", 1, "trace-1", Map.of()))
                // 断言结果或异常属于指定类型。
                .isInstanceOf(IllegalArgumentException.class)
                // 检查异常消息是否符合当前场景的约定。
                .hasMessageContaining("id");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证分页结果拒绝非法分页元数据。
    void pageEnvelopeRejectsInvalidMetadata() {
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> new com.example.smartmall.shared.pagination.PageResponse<>(
                        // 通过 `java.util.List.of(), -1, 20, 0, 0))` 完成当前依赖调用或数据转换。
                        java.util.List.of(), -1, 20, 0, 0))
                // 断言结果或异常属于指定类型。
                .isInstanceOf(IllegalArgumentException.class);
    }
}
