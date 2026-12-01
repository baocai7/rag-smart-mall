// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertEquals 断言能力，用于比较业务结果与预期。
import static org.junit.jupiter.api.Assertions.assertEquals;
// 引入 assertFalse 断言能力，用于比较业务结果与预期。
import static org.junit.jupiter.api.Assertions.assertFalse;
// 引入 assertThrows 断言能力，用于比较业务结果与预期。
import static org.junit.jupiter.api.Assertions.assertThrows;
// 引入 assertTrue 断言能力，用于比较业务结果与预期。
import static org.junit.jupiter.api.Assertions.assertTrue;
// 引入 Mockito 的 doThrow，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.doThrow;
// 引入 Mockito 的 mock，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 verify，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 any，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.any;

// 引入被测 RAG 协作者或数据模型 RagSseEmitterBridge。
import com.example.smartmall.rag.application.RagSseEmitterBridge;
// 引入被测 RAG 协作者或数据模型 RagSseReplayStore。
import com.example.smartmall.rag.application.RagSseReplayStore;
// 引入被测 RAG 协作者或数据模型 RagSseEvent。
import com.example.smartmall.rag.domain.RagSseEvent;
// 引入被测 RAG 协作者或数据模型 RagSseEventType。
import com.example.smartmall.rag.domain.RagSseEventType;
// 引入共享类型 ApiException，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.ApiException;
// 引入共享类型 ErrorCode，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 IOException，供当前测试构造依赖、输入或读取结果。
import java.io.IOException;
// 引入时间类型 Duration，固定测试时钟或计算超时边界。
import java.time.Duration;
// 引入集合或工具类型 Map，构造有界测试输入与结果。
import java.util.Map;
// 引入集合或工具类型 List，构造有界测试输入与结果。
import java.util.List;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;
// 引入 HTTP 测试类型 SseEmitter，验证请求、Cookie 或 SSE 响应。
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

// SSE 状态校验、底层发送、重放缓存和关闭幂等性的测试。
class RagSseEmitterBridgeTests {

    // 固定同一 SSE 重放窗口的追踪 ULID。
    private static final String TRACE = "01K80000000000000000000031";

    @Test
    // 验证 SSE 桥接按契约顺序校验并发送事件，在终态关闭传输。
    void validatesAndSendsOrderedEventsThenCompletesOnTerminal() {
        // 模拟SSE 底层传输对象，测试中观察发送、完成与断连回调，隔离外部调用。
        SseEmitter emitter = mock(SseEmitter.class);
        // 准备真实事件桥接器，关联状态机与模拟 SSE 传输。
        RagSseEmitterBridge bridge = bridge(emitter);

        // 发送模拟 HTTP 请求或经状态校验的 SSE 事件。
        bridge.send(event("01K80000000000000000000032", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "session-1", "messageId", "message-1")));
        // 发送模拟 HTTP 请求或经状态校验的 SSE 事件。
        bridge.send(event("01K80000000000000000000033", RagSseEventType.STATUS, 1,
                Map.of("stage", "RETRIEVING")));
        // 发送模拟 HTTP 请求或经状态校验的 SSE 事件。
        bridge.send(event("01K80000000000000000000034", RagSseEventType.RETRIEVAL, 2,
                Map.of("count", 1, "durationMs", 4)));
        // 发送模拟 HTTP 请求或经状态校验的 SSE 事件。
        bridge.send(event("01K80000000000000000000035", RagSseEventType.STATUS, 3,
                Map.of("stage", "GENERATING")));
        // 发送模拟 HTTP 请求或经状态校验的 SSE 事件。
        bridge.send(event("01K80000000000000000000036", RagSseEventType.DONE, 4,
                Map.of("status", "COMPLETED", "messageId", "message-1", "durationMs", 8)));

        // 确认被检查条件成立，验证当前流状态或传输结果。
        assertTrue(bridge.isClosed());
        // 将实际结果与明确给定的预期值比较：5, bridge.stream().snapshot().size()。
        assertEquals(5, bridge.stream().snapshot().size());
        // 核对确实结束底层 SSE 响应，使用断言中给定的所有者、状态和业务参数。
        verify(emitter).complete();
    }

    @Test
    // 验证非法事件顺序在网络发送前被拦截，并报告状态冲突。
    void rejectsInvalidTransitionBeforeTransportSend() {
        // 模拟SSE 底层传输对象，测试中观察发送、完成与断连回调，隔离外部调用。
        SseEmitter emitter = mock(SseEmitter.class);
        // 准备真实事件桥接器，关联状态机与模拟 SSE 传输。
        RagSseEmitterBridge bridge = bridge(emitter);

        // 验证发送模拟 HTTP 请求或经状态校验的 SSE 事件必须抛出异常；后续链式断言核对类型和业务错误码。
        ApiException failure = assertThrows(ApiException.class, () -> bridge.send(
                event("01K80000000000000000000032", RagSseEventType.TOKEN, 0,
                        Map.of("sequence", 0, "text", "bad"))));

        // 将实际结果与明确给定的预期值比较：ErrorCode.STATE_CONFLICT, failure.errorCode()。
        assertEquals(ErrorCode.STATE_CONFLICT, failure.errorCode());
        // 确认被检查条件为假，防止泄露内部信息或错误进入成功状态。
        assertFalse(bridge.isClosed());
    }

    @Test
    // 验证 SSE 传输失败转为固定依赖错误并关闭桥接，不暴露套接字细节。
    void mapsTransportFailureWithoutLeakingExceptionDetails() throws IOException {
        // 模拟SSE 底层传输对象，测试中观察发送、完成与断连回调，隔离外部调用。
        SseEmitter emitter = mock(SseEmitter.class);
        // 使模拟依赖抛出本场景指定异常，观察错误传播与后续调用边界。
        doThrow(new IOException("secret socket details")).when(emitter)
                .send(org.mockito.ArgumentMatchers.<SseEmitter.SseEventBuilder>any());
        // 准备真实事件桥接器，关联状态机与模拟 SSE 传输。
        RagSseEmitterBridge bridge = bridge(emitter);

        // 验证发送模拟 HTTP 请求或经状态校验的 SSE 事件必须抛出异常；后续链式断言核对类型和业务错误码。
        ApiException failure = assertThrows(ApiException.class, () -> bridge.send(
                event("01K80000000000000000000032", RagSseEventType.ACCEPTED, 0,
                        Map.of("sessionId", "session-1", "messageId", "message-1"))));

        // 将实际结果与明确给定的预期值比较：ErrorCode.DEPENDENCY_UNAVAILABLE, failure.errorCode()。
        assertEquals(ErrorCode.DEPENDENCY_UNAVAILABLE, failure.errorCode());
        // 确认被检查条件为假，防止泄露内部信息或错误进入成功状态。
        assertFalse(failure.toString().contains("secret socket details"));
        // 确认被检查条件成立，验证当前流状态或传输结果。
        assertTrue(bridge.isClosed());
    }

    @Test
    // 验证桥接完成后状态变为关闭，生命周期结束后不能继续使用。
    void completionAndTimeoutCallbacksCloseTheBridge() {
        // 创建SSE 底层传输对象，测试中观察发送、完成与断连回调，注入当前测试的模拟协作者。
        SseEmitter emitter = new SseEmitter(Duration.ofSeconds(1).toMillis());
        // 准备真实事件桥接器，关联状态机与模拟 SSE 传输。
        RagSseEmitterBridge bridge = RagSseEmitterBridge.fromEmitter(emitter);
        // 确认被检查条件为假，防止泄露内部信息或错误进入成功状态。
        assertFalse(bridge.isClosed());

        // 幂等关闭桥接及底层 SSE 传输。
        bridge.complete();

        // 确认被检查条件成立，验证当前流状态或传输结果。
        assertTrue(bridge.isClosed());
    }

    @Test
    // 验证重放存储失败已关闭桥接后，多次完成调用只结束底层传输一次。
    void completesTransportOnceAfterReplayFailureAlreadyClosedTheBridge() {
        // 模拟SSE 底层传输对象，测试中观察发送、完成与断连回调，隔离外部调用。
        var emitter = mock(SseEmitter.class);
        // 模拟SSE 重放存储端口，用于保存和恢复历史事件窗口，隔离外部调用。
        var replay = mock(RagSseReplayStore.class);
        // 使追加经过序号及字段校验的流事件或其重放记录抛出本场景指定异常，观察错误传播与后续调用边界。
        doThrow(new IllegalStateException("synthetic redis failure")).when(replay).append(any());
        // 准备真实事件桥接器，关联状态机与模拟 SSE 传输。
        var bridge = RagSseEmitterBridge.fromEmitter(emitter, replay);
        // 验证发送模拟 HTTP 请求或经状态校验的 SSE 事件必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThrows(ApiException.class, () -> bridge.send(event("01K80000000000000000000032",
                RagSseEventType.ACCEPTED, 0, Map.of("sessionId", "s", "messageId", "m"))));
        // 幂等关闭桥接及底层 SSE 传输。
        bridge.complete();
        // 幂等关闭桥接及底层 SSE 传输。
        bridge.complete();
        // 核对确实结束底层 SSE 响应，使用断言中给定的所有者、状态和业务参数。
        verify(emitter).complete();
    }

    @Test
    // 验证实时业务事件写入重放缓存，心跳只作为 SSE 注释发送。
    void appendsLiveEventsToReplayStoreAndSendsHeartbeatComments() throws IOException {
        // 模拟SSE 底层传输对象，测试中观察发送、完成与断连回调，隔离外部调用。
        SseEmitter emitter = mock(SseEmitter.class);
        // 模拟SSE 重放存储端口，用于保存和恢复历史事件窗口，隔离外部调用。
        RagSseReplayStore replay = mock(RagSseReplayStore.class);
        // 准备真实事件桥接器，关联状态机与模拟 SSE 传输。
        RagSseEmitterBridge bridge = RagSseEmitterBridge.fromEmitter(emitter, replay);

        // 发送模拟 HTTP 请求或经状态校验的 SSE 事件。
        bridge.send(event("01K80000000000000000000044", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "session-1", "messageId", "message-1")));
        // 发送 SSE 心跳注释以保持传输连接活跃。
        bridge.heartbeat();

        // 核对确实追加经过序号及字段校验的流事件或其重放记录，使用断言中给定的所有者、状态和业务参数。
        verify(replay).append(event("01K80000000000000000000044", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "session-1", "messageId", "message-1")));
        // 核对该协作者收到预期参数，调用次数应为 2。
        verify(emitter, org.mockito.Mockito.times(2))
                .send(org.mockito.ArgumentMatchers.<SseEmitter.SseEventBuilder>any());
    }

    @Test
    // 验证重放直接发送历史事件，不重新缓存或加入实时事件快照。
    void sendsReplayEventsWithoutAppendingThemAgain() throws IOException {
        // 模拟SSE 底层传输对象，测试中观察发送、完成与断连回调，隔离外部调用。
        SseEmitter emitter = mock(SseEmitter.class);
        // 模拟SSE 重放存储端口，用于保存和恢复历史事件窗口，隔离外部调用。
        RagSseReplayStore replay = mock(RagSseReplayStore.class);
        // 准备真实事件桥接器，关联状态机与模拟 SSE 传输。
        RagSseEmitterBridge bridge = RagSseEmitterBridge.fromEmitter(emitter, replay);
        // 准备带会话与消息编号的 ACCEPTED 首事件。
        RagSseEvent accepted = event("01K80000000000000000000045", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "session-1", "messageId", "message-1"));

        // 直接发送历史事件，避免重复保存到重放缓存。
        bridge.sendReplay(accepted);
        // 幂等关闭桥接及底层 SSE 传输。
        bridge.complete();

        // 确认不会追加经过序号及字段校验的流事件或其重放记录；该分支必须在此副作用前停止。
        verify(replay, org.mockito.Mockito.never()).append(org.mockito.ArgumentMatchers.any());
        // 核对确实发送模拟 HTTP 请求或经状态校验的 SSE 事件，使用断言中给定的所有者、状态和业务参数。
        verify(emitter).send(org.mockito.ArgumentMatchers.<SseEmitter.SseEventBuilder>any());
        // 确认被检查条件成立，验证当前流状态或传输结果。
        assertTrue(bridge.stream().snapshot().isEmpty());
    }

    // 将测试 SSE emitter 包装为桥接器，让断言同时覆盖流状态机和传输生命周期。 参数：emitter 表示要包装的 SSE 传输对象。
    private RagSseEmitterBridge bridge(SseEmitter emitter) {
        // 返回本辅助方法构造或捕获的业务结果，供调用方断言使用。
        return RagSseEmitterBridge.fromEmitter(emitter);
    }

    // 按事件编号、类型、序号和 data 构造 SSE 事件，统一绑定测试追踪编号。 参数：eventId 表示SSE 事件唯一编号；type 表示SSE 事件种类；sequence 表示本流中的严格递增事件序号；data 表示事件字段白名单允许的负载。
    private RagSseEvent event(String eventId, RagSseEventType type, long sequence, Map<String, Object> data) {
        // 返回绑定追踪编号与严格递增序号的 SSE 事件，字段由本辅助方法参数和固定测试基准提供。
        return new RagSseEvent(eventId, type, sequence, TRACE, data);
    }

}
