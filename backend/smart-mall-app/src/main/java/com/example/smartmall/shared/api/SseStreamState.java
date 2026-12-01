// 声明共享 API 契约包，集中定义各模块共用的响应、路径和 SSE 数据结构。
package com.example.smartmall.shared.api;

// 引入 Set，用于集合、空值包装或通用工具。
import java.util.Set;

// 校验 SSE 事件序号严格递增，并阻止终态事件之后继续写入。
public final class SseStreamState {

    // 定义 TERMINAL_TYPES 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final Set<String> TERMINAL_TYPES = Set.of("done", "error");
    // 初始化最后事件序号（long），保存当前对象需要的状态。
    private long lastSequence = -1;
    // 保存终态标记（boolean）；由构造器或依赖注入提供。
    private boolean terminal;

    // 拒绝空事件、终态之后的事件以及非递增序号，再更新最后序号和终态标记。
    public void accept(SseEvent<?> event) {
        // 检查 事件未提供；条件满足时拒绝当前输入或状态。
        if (event == null) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalArgumentException("event must not be null");
        }
        // 流已经收到 done 或 error 时拒绝继续接收任何事件。
        if (terminal) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalStateException("SSE stream already has a terminal event");
        }
        // 拒绝重复或倒退的序号，要求事件序列严格递增。
        if (event.sequence() <= lastSequence) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalStateException("SSE sequence must increase monotonically");
        }
        // 保存已接受事件的序号，作为下一次递增检查的基准。
        lastSequence = event.sequence();
        // 当事件类型为 done 或 error 时，把当前流标记为终态。
        terminal = TERMINAL_TYPES.contains(event.type());
    }

    // 读取最后接受的 SSE 事件序号。
    public long lastSequence() {
        // 返回 最后事件序号，作为当前方法的处理结果。
        return lastSequence;
    }

    // 读取当前 SSE 流是否已经终结。
    public boolean terminal() {
        // 返回 终态标记，作为当前方法的处理结果。
        return terminal;
    }
}
