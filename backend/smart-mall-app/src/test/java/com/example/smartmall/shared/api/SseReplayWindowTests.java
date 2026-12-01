// 声明共享 API 契约包，集中定义各模块共用的响应、路径和 SSE 数据结构。
package com.example.smartmall.shared.api;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 Clock，用于时间表示与可替换时钟。
import java.time.Clock;
// 引入 Duration，用于时间表示与可替换时钟。
import java.time.Duration;
// 引入 Instant，用于时间表示与可替换时钟。
import java.time.Instant;
// 引入 ZoneOffset，用于时间表示与可替换时钟。
import java.time.ZoneOffset;
// 引入 AtomicReference，用于集合、空值包装或通用工具。
import java.util.concurrent.atomic.AtomicReference;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;

// 验证 SseReplayWindow 的实现、边界和失败处理；下方用例给出具体场景。
class SseReplayWindowTests {

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证只重放指定事件之后的内容，不重复返回游标事件。
    void replaysOnlyEventsAfterLastEventId() {
        // 计算window（SseReplayWindow<String>）：`window(Instant.parse("2026-10-09T00:00:00Z"))`。
        SseReplayWindow<String> window = window(Instant.parse("2026-10-09T00:00:00Z"));
        // 追加文本或查询条件：window.append(event("e0", 0))。
        window.append(event("e0", 0));
        // 追加文本或查询条件：window.append(event("e1", 1))。
        window.append(event("e1", 1));
        // 追加文本或查询条件：window.append(event("e2", 2))。
        window.append(event("e2", 2));

        // 开始校验实际结果 window.replayAfter("e0")).extracting(SseEvent::id)，后续链式断言给出期望。
        assertThat(window.replayAfter("e0")).extracting(SseEvent::id)
                // 断言集合内容及顺序与指定期望完全一致。
                .containsExactly("e1", "e2");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证事件数量上限有效，重复 ID 只保留较新的事件。
    void boundsReplayByEventCountAndKeepsNewestDuplicateId() {
        // 创建window（SseReplayWindow<String>），初始化参数见当前表达式。
        SseReplayWindow<String> window = new SseReplayWindow<>(Duration.ofMinutes(5), 2,
                // 通过 `Clock.fixed(Instant.parse("2026-10-09T00:00:00Z"), ZoneOffset.UTC))` 完成当前依赖调用或数据转换。
                Clock.fixed(Instant.parse("2026-10-09T00:00:00Z"), ZoneOffset.UTC));
        // 追加文本或查询条件：window.append(event("e0", 0))。
        window.append(event("e0", 0));
        // 追加文本或查询条件：window.append(event("e1", 1))。
        window.append(event("e1", 1));
        // 追加文本或查询条件：window.append(event("e1", 2))。
        window.append(event("e1", 2));
        // 追加文本或查询条件：window.append(event("e2", 3))。
        window.append(event("e2", 3));

        // 开始校验实际结果 window.replayAfter(null)).extracting(SseEvent::id)，后续链式断言给出期望。
        assertThat(window.replayAfter(null)).extracting(SseEvent::id)
                // 断言集合内容及顺序与指定期望完全一致。
                .containsExactly("e1", "e2");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证超过时间窗口的事件不会被重放。
    void expiredEventsAreNotReplayed() {
        // 创建时钟（MutableClock），初始化参数见当前表达式。
        MutableClock clock = new MutableClock(Instant.parse("2026-10-09T00:00:00Z"));
        // 创建window（SseReplayWindow<String>），初始化参数见当前表达式。
        SseReplayWindow<String> window = new SseReplayWindow<>(Duration.ofMinutes(5), 200, clock);
        // 追加文本或查询条件：window.append(event("e0", 0))。
        window.append(event("e0", 0));
        // 通过 `clock.set(clock.instant().plus(Duration.ofMinutes(6)))` 完成当前依赖调用或数据转换。
        clock.set(clock.instant().plus(Duration.ofMinutes(6)));

        // 开始校验实际结果 window.replayAfter(null)).isEmpty()，后续链式断言给出期望。
        assertThat(window.replayAfter(null)).isEmpty();
    }

    // 创建使用可控时钟和指定容量的 SSE 重放窗口。
    private SseReplayWindow<String> window(Instant now) {
        // 返回 `window(Duration.ofMinutes(5), 200, now)`，作为当前方法的处理结果。
        return window(Duration.ofMinutes(5), 200, now);
    }

    // 创建使用可控时钟和指定容量的 SSE 重放窗口。
    private SseReplayWindow<String> window(Duration age, int size, Instant now) {
        // 创建并返回 SseReplayWindow<> 结果，字段值由当前表达式给出。
        return new SseReplayWindow<>(age, size, Clock.fixed(now, ZoneOffset.UTC));
    }

    // 构造具有给定标识与序号的 SSE 测试事件。
    private SseEvent<String> event(String id, long sequence) {
        // 创建并返回 SseEvent<> 结果，字段值由当前表达式给出。
        return new SseEvent<>(id, "token", sequence, "trace-1", "payload");
    }

    // 验证 SseReplayWindow 的实现、边界和失败处理；下方用例给出具体场景。
    private static final class MutableClock extends Clock {
        // 保存当前值（AtomicReference<Instant>）；由构造器或依赖注入提供。
        private final AtomicReference<Instant> current;

        // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
        private MutableClock(Instant initial) {
            // 把 `new AtomicReference<>(initial)` 保存到当前值。
            current = new AtomicReference<>(initial);
        }

        // 实现或覆盖父类型约定的方法，签名由编译器检查。
        @Override
        // 返回测试时钟使用的时区。
        public ZoneOffset getZone() {
            // 返回 `ZoneOffset.UTC`，作为当前方法的处理结果。
            return ZoneOffset.UTC;
        }

        // 实现或覆盖父类型约定的方法，签名由编译器检查。
        @Override
        // 按指定时区返回测试时钟视图。
        public Clock withZone(java.time.ZoneId zone) {
            // 返回 this，作为当前方法的处理结果。
            return this;
        }

        // 实现或覆盖父类型约定的方法，签名由编译器检查。
        @Override
        // 返回测试时钟保存的当前时刻。
        public Instant instant() {
            // 返回 `current.get()`，作为当前方法的处理结果。
            return current.get();
        }

        // 移动测试时钟，以验证时间窗口到期行为。
        private void set(Instant instant) {
            // 通过 `current.set(instant)` 完成当前依赖调用或数据转换。
            current.set(instant);
        }
    }
}
