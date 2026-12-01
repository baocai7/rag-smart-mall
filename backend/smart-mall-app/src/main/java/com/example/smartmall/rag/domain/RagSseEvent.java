package com.example.smartmall.rag.domain;

// 引入 BigDecimal，提供时间、集合、数值或传输等基础类型。
import java.math.BigDecimal;
// 引入 BigInteger，提供时间、集合、数值或传输等基础类型。
import java.math.BigInteger;
// 引入 ArrayList，提供时间、集合、数值或传输等基础类型。
import java.util.ArrayList;
// 引入 Collections，提供时间、集合、数值或传输等基础类型。
import java.util.Collections;
// 引入 LinkedHashMap，提供时间、集合、数值或传输等基础类型。
import java.util.LinkedHashMap;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;
// 引入 Map，提供时间、集合、数值或传输等基础类型。
import java.util.Map;
// 引入 Objects，提供时间、集合、数值或传输等基础类型。
import java.util.Objects;

// 单个 SSE 事件的不可变快照；递归冻结数据，仅接收可表示为 JSON 的值。
public record RagSseEvent(
        // 单条 SSE 事件的唯一标识。
        String eventId,
        RagSseEventType type,
        // 事件流内严格递增的序号。
        long sequence,
        // 本次请求追踪号，用于关联流事件和审计。
        String traceId,
        // 递归冻结后的 JSON 兼容事件数据。
        Map<String, Object> data) {

    // 固定事件标识、类型与追踪号，并保护嵌套数据不被后续修改。
    public RagSseEvent {
        // 事件 ID 必须存在，格式由流级校验负责。
        eventId = Objects.requireNonNull(eventId, "eventId");
        // 事件类型必须存在，供状态机和序列化使用。
        type = Objects.requireNonNull(type, "type");
        // 追踪号必须存在，关联同一请求的事件。
        traceId = Objects.requireNonNull(traceId, "traceId");
        // 非空数据递归复制和冻结，空数据留给流级契约校验拒绝。
        data = data == null ? null : freezeMap(data);
    }

    // 复制顶层数据映射，保留插入顺序并递归冻结成员。
    private static Map<String, Object> freezeMap(Map<String, Object> value) {
        // 使用有序映射，保持事件数据遍历和序列化顺序稳定。
        Map<String, Object> copy = new LinkedHashMap<>();
        // 逐个检查键并冻结对应值，覆盖嵌套对象。
        for (var entry : value.entrySet()) {
            // 顶层键不能为空，保证 JSON 对象字段有效。
            if (entry.getKey() == null) {
                // 非法字段名不能进入事件数据。
                throw new IllegalArgumentException("SSE data keys must be strings.");
            }
            // 将每个顶层字段的值替换为冻结后的独立副本。
            copy.put(entry.getKey(), freeze(entry.getValue()));
        }
        // 返回不可修改映射，阻止事件入流后被改变。
        return Collections.unmodifiableMap(copy);
    }

    // 递归处理 JSON 基础值、字符串键映射与可迭代数组，拒绝任意业务对象。
    private static Object freeze(Object value) {
        // null、文本、布尔及数字都属于可直接保存的基础值。
        if (value == null || value instanceof String || value instanceof Boolean || value instanceof Byte
                || value instanceof Short || value instanceof Integer || value instanceof Long
                || value instanceof Float || value instanceof Double || value instanceof BigInteger
                || value instanceof BigDecimal) {
            // 基础值本身不可变，无需另建容器。
            return value;
        }
        // 嵌套映射逐项转换成字符串键的不可变对象。
        if (value instanceof Map<?, ?> map) {
            // 使用有序映射，保持事件数据遍历和序列化顺序稳定。
            Map<String, Object> copy = new LinkedHashMap<>();
            // 逐个检查键并冻结对应值，覆盖嵌套对象。
            for (var entry : map.entrySet()) {
                // 嵌套对象的键也必须是字符串，不能依靠隐式 toString 转换。
                if (!(entry.getKey() instanceof String key)) {
                    // 非法字段名不能进入事件数据。
                    throw new IllegalArgumentException("SSE data keys must be strings.");
                }
                // 嵌套字段值递归冻结后再写入副本。
                copy.put(key, freeze(entry.getValue()));
            }
            // 返回不可修改映射，阻止事件入流后被改变。
            return Collections.unmodifiableMap(copy);
        }
        // 将任意可迭代集合转成冻结后的 JSON 数组表示。
        if (value instanceof Iterable<?> iterable) {
            // 创建独立数组副本，隔离原集合的后续修改。
            List<Object> copy = new ArrayList<>();
            // 逐个处理数组元素，包括其中的嵌套容器。
            for (Object item : iterable) {
                // 将递归冻结结果加入数组副本。
                copy.add(freeze(item));
            }
            // 返回不可修改数组，完成深层容器保护。
            return Collections.unmodifiableList(copy);
        }
        // 拒绝不能按此契约可靠表示为 JSON 的任意对象。
        throw new IllegalArgumentException("SSE data must contain only JSON-compatible values.");
    }
}
