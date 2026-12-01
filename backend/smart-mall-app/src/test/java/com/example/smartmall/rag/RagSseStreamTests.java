// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入被测 RAG 协作者或数据模型 RagSseEvent。
import com.example.smartmall.rag.domain.RagSseEvent;
// 引入被测 RAG 协作者或数据模型 RagSseEventType。
import com.example.smartmall.rag.domain.RagSseEventType;
// 引入被测 RAG 协作者或数据模型 RagSseStream。
import com.example.smartmall.rag.domain.RagSseStream;
// 引入共享类型 ApiException，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.ApiException;
// 引入共享类型 ErrorCode，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.ErrorCode;
// 引入集合或工具类型 Map，构造有界测试输入与结果。
import java.util.Map;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// SSE 事件序号、字段白名单与单一终态契约的测试。
class RagSseStreamTests {

    // 固定同一生成流的追踪 ULID。
    private static final String TRACE_ID = "01K80000000000000000000031";

    @Test
    // 验证流状态机接受规定事件顺序，进入终态后拒绝第二个终止事件。
    void acceptsContractOrderAndAllowsOnlyOneTerminalEvent() {
        // 创建SSE 事件状态机，约束首事件、连续序号与单一终态，注入当前测试的模拟协作者。
        RagSseStream stream = new RagSseStream();
        // 追加经过序号及字段校验的流事件或其重放记录。
        stream.append(event("01K80000000000000000000032", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "s-1", "messageId", "m-1")));
        // 追加经过序号及字段校验的流事件或其重放记录。
        stream.append(event("01K80000000000000000000033", RagSseEventType.STATUS, 1,
                Map.of("stage", "RETRIEVING")));
        // 追加经过序号及字段校验的流事件或其重放记录。
        stream.append(event("01K80000000000000000000034", RagSseEventType.RETRIEVAL, 2,
                Map.of("count", 2, "durationMs", 15)));
        // 追加经过序号及字段校验的流事件或其重放记录。
        stream.append(event("01K80000000000000000000035", RagSseEventType.STATUS, 3,
                Map.of("stage", "GENERATING")));
        // 追加经过序号及字段校验的流事件或其重放记录。
        stream.append(event("01K80000000000000000000036", RagSseEventType.DONE, 4,
                Map.of("status", "COMPLETED", "messageId", "m-1", "durationMs", 22)));

        // 检查流是否已进入单一终态应为真。
        assertThat(stream.terminal()).isTrue();
        // 检查本轮已记录的 SSE 事件序列；接下来的断言核对精确值、顺序或可用性。
        assertThat(stream.snapshot()).extracting(RagSseEvent::type)
                // 要求前述实际结果逐项且按顺序等于 RagSseEventType.ACCEPTED, RagSseEventType.STATUS,。
                .containsExactly(RagSseEventType.ACCEPTED, RagSseEventType.STATUS,
                        RagSseEventType.RETRIEVAL, RagSseEventType.STATUS, RagSseEventType.DONE);
        // 验证追加经过序号及字段校验的流事件或其重放记录必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> stream.append(event("01K80000000000000000000037", RagSseEventType.ERROR, 5,
                Map.of("code", "LATE", "message", "late", "retryable", false))))
                // 要求前述实际结果异常类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 从前述结果提取业务字段，再比较其值、顺序或错误码。
                .extracting(error -> ((ApiException) error).errorCode())
                // 要求前述实际结果等于 ErrorCode.STATE_CONFLICT。
                .isEqualTo(ErrorCode.STATE_CONFLICT);
    }

    @Test
    // 验证非法首事件、重复序号、未授权字段及敏感字段均被拒绝。
    void rejectsWrongFirstEventDuplicateSequenceMissingFieldsAndSecrets() {
        // 创建SSE 事件状态机，约束首事件、连续序号与单一终态，注入当前测试的模拟协作者。
        RagSseStream stream = new RagSseStream();
        // 验证追加经过序号及字段校验的流事件或其重放记录必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> stream.append(event("01K80000000000000000000037", RagSseEventType.STATUS, 0,
                Map.of("stage", "RETRIEVING")))).isInstanceOf(ApiException.class);
        // 追加经过序号及字段校验的流事件或其重放记录。
        stream.append(event("01K80000000000000000000038", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "s-1", "messageId", "m-1")));
        // 验证追加经过序号及字段校验的流事件或其重放记录必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> stream.append(event("01K80000000000000000000039", RagSseEventType.TOKEN, 0,
                Map.of("sequence", 0, "text", "x")))).isInstanceOf(ApiException.class);
        // 验证追加经过序号及字段校验的流事件或其重放记录必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> stream.append(event("01K8000000000000000000003A", RagSseEventType.TOKEN, 1,
                Map.of("sequence", 1, "text", "x", "apiKey", "secret")))).isInstanceOf(ApiException.class);
        // 验证追加经过序号及字段校验的流事件或其重放记录必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> stream.append(event("01K8000000000000000000003B", RagSseEventType.STATUS, 1,
                Map.of("stage", "UNKNOWN")))).isInstanceOf(ApiException.class);
    }

    @Test
    // 验证追踪与事件编号必须合法，DONE 事件只允许完成语义。
    void requiresUlidTraceIdAndTypedDoneStatus() {
        // 创建SSE 事件状态机，约束首事件、连续序号与单一终态，注入当前测试的模拟协作者。
        RagSseStream stream = new RagSseStream();
        // 验证追加经过序号及字段校验的流事件或其重放记录必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> stream.append(new RagSseEvent("event", RagSseEventType.ACCEPTED, 0,
                "trace", Map.of("sessionId", "s", "messageId", "m")))).isInstanceOf(ApiException.class);
        // 追加经过序号及字段校验的流事件或其重放记录。
        stream.append(event("01K8000000000000000000003C", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "s", "messageId", "m")));
        // 验证追加经过序号及字段校验的流事件或其重放记录必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> stream.append(event("01K8000000000000000000003D", RagSseEventType.DONE, 1,
                Map.of("status", "FAILED", "messageId", "m", "durationMs", 1)))).isInstanceOf(ApiException.class);
    }

    @Test
    // 验证引用省略可选页码或商品字段时仍可构成合法完成流。
    void acceptsCitationWithoutOptionalPageOrProductFields() {
        // 创建SSE 事件状态机，约束首事件、连续序号与单一终态，注入当前测试的模拟协作者。
        RagSseStream stream = new RagSseStream();
        // 追加经过序号及字段校验的流事件或其重放记录。
        stream.append(event("01K8000000000000000000003E", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "s-1", "messageId", "m-1")));
        // 追加经过序号及字段校验的流事件或其重放记录。
        stream.append(event("01K8000000000000000000003F", RagSseEventType.STATUS, 1,
                Map.of("stage", "RETRIEVING")));
        // 追加经过序号及字段校验的流事件或其重放记录。
        stream.append(event("01K80000000000000000000040", RagSseEventType.RETRIEVAL, 2,
                Map.of("count", 1, "durationMs", 1)));
        // 追加经过序号及字段校验的流事件或其重放记录。
        stream.append(event("01K80000000000000000000041", RagSseEventType.STATUS, 3,
                Map.of("stage", "GENERATING")));
        // 追加经过序号及字段校验的流事件或其重放记录。
        stream.append(event("01K80000000000000000000042", RagSseEventType.CITATION, 4,
                Map.of("index", 1, "sourceId", "10", "sourceTitle", "Return policy", "quote", "Seven days")));
        // 追加经过序号及字段校验的流事件或其重放记录。
        stream.append(event("01K80000000000000000000043", RagSseEventType.DONE, 5,
                Map.of("status", "COMPLETED", "messageId", "m-1", "durationMs", 1)));

        // 检查流是否已进入单一终态应为真。
        assertThat(stream.terminal()).isTrue();
    }

    // 按事件编号、类型、序号和 data 构造 SSE 事件，统一绑定测试追踪编号。 参数：eventId 表示SSE 事件唯一编号；type 表示SSE 事件种类；sequence 表示本流中的严格递增事件序号；data 表示事件字段白名单允许的负载。
    private RagSseEvent event(String eventId, RagSseEventType type, long sequence, Map<String, Object> data) {
        // 返回绑定追踪编号与严格递增序号的 SSE 事件，字段由本辅助方法参数和固定测试基准提供。
        return new RagSseEvent(eventId, type, sequence, TRACE_ID, data);
    }
}
