// 声明共享 API 契约包，集中定义各模块共用的响应、路径和 SSE 数据结构。
package com.example.smartmall.shared.api;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;
// 静态引入 assertThatThrownBy，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;

// 验证 SseStreamState 的实现、边界和失败处理；下方用例给出具体场景。
class SseStreamStateTests {

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证 SSE 序号可以从零开始并严格递增。
    void acceptsIncreasingEventsStartingAtZero() {
        // 创建state（SseStreamState），初始化参数见当前表达式。
        SseStreamState state = new SseStreamState();

        // 处理当前事件或回调结果；具体参数见本行。
        state.accept(event("accepted", 0));
        // 处理当前事件或回调结果；具体参数见本行。
        state.accept(event("token", 2));

        // 开始校验实际结果 state.lastSequence()).isEqualTo(2)，后续链式断言给出期望。
        assertThat(state.lastSequence()).isEqualTo(2);
        // 开始校验实际结果 state.terminal()).isFalse()，后续链式断言给出期望。
        assertThat(state.terminal()).isFalse();
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证重复或倒退的事件序号被拒绝。
    void rejectsDuplicateOrBackwardSequence() {
        // 创建state（SseStreamState），初始化参数见当前表达式。
        SseStreamState state = new SseStreamState();
        // 处理当前事件或回调结果；具体参数见本行。
        state.accept(event("status", 1));

        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> state.accept(event("token", 1)))
                // 断言结果或异常属于指定类型。
                .isInstanceOf(IllegalStateException.class);
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> state.accept(event("token", 0)))
                // 断言结果或异常属于指定类型。
                .isInstanceOf(IllegalStateException.class);
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证流只接受一个终态事件，终态后不能再写入。
    void allowsOnlyOneTerminalEvent() {
        // 创建state（SseStreamState），初始化参数见当前表达式。
        SseStreamState state = new SseStreamState();
        // 处理当前事件或回调结果；具体参数见本行。
        state.accept(event("done", 0));

        // 开始校验实际结果 state.terminal()).isTrue()，后续链式断言给出期望。
        assertThat(state.terminal()).isTrue();
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> state.accept(event("error", 1)))
                // 断言结果或异常属于指定类型。
                .isInstanceOf(IllegalStateException.class);
    }

    // 构造具有给定标识与序号的 SSE 测试事件。
    private SseEvent<String> event(String type, long sequence) {
        // 创建并返回 SseEvent<> 结果，字段值由当前表达式给出。
        return new SseEvent<>("event-" + sequence, type, sequence, "trace-1", "payload");
    }
}
