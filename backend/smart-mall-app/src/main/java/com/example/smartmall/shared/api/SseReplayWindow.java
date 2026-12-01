// 声明共享 API 契约包，集中定义各模块共用的响应、路径和 SSE 数据结构。
package com.example.smartmall.shared.api;

// 引入 Clock，用于时间表示与可替换时钟。
import java.time.Clock;
// 引入 Duration，用于时间表示与可替换时钟。
import java.time.Duration;
// 引入 Instant，用于时间表示与可替换时钟。
import java.time.Instant;
// 引入 ArrayDeque，用于集合、空值包装或通用工具。
import java.util.ArrayDeque;
// 引入 ArrayList，用于集合、空值包装或通用工具。
import java.util.ArrayList;
// 引入 Deque，用于集合、空值包装或通用工具。
import java.util.Deque;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;

// 维护单个内存事件窗口：按保存时间和事件数量淘汰，支持从指定事件之后重放。
public final class SseReplayWindow<T> {

    // 保存最长保留时间（Duration）；由构造器或依赖注入提供。
    private final Duration maxAge;
    // 保存最大事件数量（int）；由构造器或依赖注入提供。
    private final int maxEvents;
    // 保存时钟（Clock）；由构造器或依赖注入提供。
    private final Clock clock;
    // 初始化事件队列（Deque<StoredEvent<T>>），保存当前对象需要的状态。
    private final Deque<StoredEvent<T>> events = new ArrayDeque<>();

    // 构造当前对象时校验参数边界，并按实现保存或复制字段。
    public SseReplayWindow(Duration maxAge, int maxEvents, Clock clock) {
        // 拒绝未提供、为负或为零的保留时长。
        if (maxAge == null || maxAge.isNegative() || maxAge.isZero()) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalArgumentException("maxAge must be positive");
        }
        // 要求事件容量为正数，否则无法形成可重放窗口。
        if (maxEvents <= 0) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalArgumentException("maxEvents must be positive");
        }
        // 保存最长保留时间，供当前对象后续方法使用。
        this.maxAge = maxAge;
        // 保存最大事件数量，供当前对象后续方法使用。
        this.maxEvents = maxEvents;
        // 保存传入时钟；未提供时使用 UTC 系统时钟。
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    // 清理过期事件，删除同 ID 的旧事件，再把新事件保存到队尾；超过容量时淘汰最早事件。
    public void append(SseEvent<T> event) {
        // 检查 事件未提供；条件满足时拒绝当前输入或状态。
        if (event == null) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalArgumentException("event must not be null");
        }
        // 先淘汰窗口内已经超过保留时间的事件。
        purgeExpired();
        // 删除队列中相同事件 ID 的旧副本，使重复 ID 仅保留这次追加的事件。
        events.removeIf(item -> item.event().id().equals(event.id()));
        // 把新事件及保存时刻追加到队尾，保持事件保存顺序。
        events.addLast(new StoredEvent<>(event, Instant.now(clock)));
        // 若事件数仍超出窗口容量，继续淘汰队首旧事件。
        while (events.size() > maxEvents) {
            // 移除队首最早保存的事件，满足过期或容量限制。
            events.removeFirst();
        }
    }

    // 先淘汰过期事件，再返回指定事件之后的事件；无游标时返回整个窗口，游标未找到时返回空列表。
    public List<SseEvent<T>> replayAfter(String lastEventId) {
        // 先淘汰窗口内已经超过保留时间的事件。
        purgeExpired();
        // 没有重放游标时，返回当前窗口中全部未过期事件。
        if (lastEventId == null || lastEventId.isBlank()) {
            // 剥离内部保存时刻，仅返回按队列顺序排列的事件内容。
            return events.stream().map(StoredEvent::event).toList();
        }
        // 计算是否找到游标（boolean）：false（条件不成立）。
        boolean found = false;
        // 创建待重放列表（List<SseEvent<T>>），初始化参数见当前表达式。
        List<SseEvent<T>> replay = new ArrayList<>();
        // 逐个处理 事件队列 中的 已保存事件。
        for (StoredEvent<T> stored : events) {
            // 一旦已遇到游标事件，就收集它之后的所有事件。
            if (found) {
                // 把游标之后的当前事件加入重放结果，保持原有顺序。
                replay.add(stored.event());
            // 找到游标对应的事件后开启收集；该游标事件本身不加入重放结果。
            } else if (stored.event().id().equals(lastEventId)) {
                // 标记游标已找到，后续迭代开始加入重放列表。
                found = true;
            }
        }
        // 返回集合的防御性副本，避免调用方修改内部状态。
        return List.copyOf(replay);
    }

    // 按当前时刻减去最长保留时间，从队首持续移除更早保存的事件。
    private void purgeExpired() {
        // 用当前时钟减去允许保留时长，得到过期判断的截止时刻。
        Instant cutoff = Instant.now(clock).minus(maxAge);
        // 只要队首保存时刻早于过期截止时刻，就继续从队首淘汰。
        while (!events.isEmpty() && events.peekFirst().storedAt().isBefore(cutoff)) {
            // 移除队首最早保存的事件，满足过期或容量限制。
            events.removeFirst();
        }
    }

    // 把事件与保存时刻组合为内部记录，供时间窗口按保存时间淘汰。
    private record StoredEvent<T>(SseEvent<T> event, Instant storedAt) {
    }
}
