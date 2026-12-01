// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 Mockito 的 any，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 anyList，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.anyList;
// 引入 Mockito 的 doAnswer，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.doAnswer;
// 引入 Mockito 的 mock，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 never，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.never;
// 引入 Mockito 的 verify，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 when，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.when;

// 引入被测 RAG 协作者或数据模型 ChatStreamRequest。
import com.example.smartmall.rag.api.ChatStreamRequest;
// 引入被测 RAG 协作者或数据模型 RagChatOrchestrationService。
import com.example.smartmall.rag.application.RagChatOrchestrationService;
// 引入被测 RAG 协作者或数据模型 RagConversationService。
import com.example.smartmall.rag.application.RagConversationService;
// 引入被测 RAG 协作者或数据模型 RagIntentRouter。
import com.example.smartmall.rag.application.RagIntentRouter;
// 引入被测 RAG 协作者或数据模型 RagKnowledgeRetrievalPort。
import com.example.smartmall.rag.application.RagKnowledgeRetrievalPort;
// 引入被测 RAG 协作者或数据模型 RagPromptAssembler。
import com.example.smartmall.rag.application.RagPromptAssembler;
// 引入被测 RAG 协作者或数据模型 RagSseEmitterBridge。
import com.example.smartmall.rag.application.RagSseEmitterBridge;
// 引入被测 RAG 协作者或数据模型 RagStreamExecutionService。
import com.example.smartmall.rag.application.RagStreamExecutionService;
// 引入被测 RAG 协作者或数据模型 RagAnswerCompletionService。
import com.example.smartmall.rag.application.RagAnswerCompletionService;
// 引入被测 RAG 协作者或数据模型 ChatClient。
import com.example.smartmall.rag.domain.ChatClient;
// 引入被测 RAG 协作者或数据模型 ChatMessage。
import com.example.smartmall.rag.domain.ChatMessage;
// 引入被测 RAG 协作者或数据模型 ChatMessageStatus。
import com.example.smartmall.rag.domain.ChatMessageStatus;
// 引入被测 RAG 协作者或数据模型 ChatProviderQuotaExhaustedException。
import com.example.smartmall.rag.domain.ChatProviderQuotaExhaustedException;
// 引入被测 RAG 协作者或数据模型 ChatProviderUnavailableException。
import com.example.smartmall.rag.domain.ChatProviderUnavailableException;
// 引入被测 RAG 协作者或数据模型 ChatSenderType。
import com.example.smartmall.rag.domain.ChatSenderType;
// 引入被测 RAG 协作者或数据模型 ConversationOwner。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入被测 RAG 协作者或数据模型 RagSseEventType。
import com.example.smartmall.rag.domain.RagSseEventType;
// 引入被测 RAG 协作者或数据模型 RagPromptVersion。
import com.example.smartmall.rag.domain.RagPromptVersion;
// 引入被测 RAG 协作者或数据模型 TraceSnapshot。
import com.example.smartmall.rag.domain.TraceSnapshot;
// 引入时间类型 LocalDateTime，固定测试时钟或计算超时边界。
import java.time.LocalDateTime;
// 引入集合或工具类型 List，构造有界测试输入与结果。
import java.util.List;
// 引入集合或工具类型 Map，构造有界测试输入与结果。
import java.util.Map;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;
// 引入 JUnit 的 ParameterizedTest，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 JUnit 的 ValueSource，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.params.provider.ValueSource;
// 引入 HTTP 测试类型 SseEmitter，验证请求、Cookie 或 SSE 响应。
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

// RAG 检索、证据门槛、生成、引用和终止错误的编排测试。
class RagChatOrchestrationServiceTests {

    @Test
    // 验证可靠证据通过后使用活动提示词生成文本，按序发送引用及完成事件并保存追踪事实。
    void completesWithTokensAfterRetrievalAndEvidenceGate() {
        // 创建本地意图路由器，识别风险、认证与实时工具需求，注入当前测试的模拟协作者。
        RagIntentRouter router = new RagIntentRouter();
        // 模拟知识检索端口，支持限定商品及固定当轮检索策略，隔离外部调用。
        RagKnowledgeRetrievalPort retrieval = mock(RagKnowledgeRetrievalPort.class);
        // 创建提示词组装器，隔离用户、证据、工具与约束分区，注入当前测试的模拟协作者。
        RagPromptAssembler prompts = new RagPromptAssembler();
        // 模拟聊天模型端口，测试中模拟普通完成及流式输出，隔离外部调用。
        ChatClient chat = mock(ChatClient.class);
        // 模拟会话业务服务，负责所有者校验、消息及反馈读写，隔离外部调用。
        RagConversationService conversations = mock(RagConversationService.class);
        // 准备知识证据原文，供摘录与摘要一致性校验。
        String content = "Seven days return policy";
        // 准备捕获或生成的内容摘要，用于比较实际持久化值。
        String hash = "0000000000000000000000000000000000000000000000000000000000000000";
        // 准备绑定来源、片段与得分的检索证据。
        RagKnowledgeRetrievalPort.Candidate candidate = new RagKnowledgeRetrievalPort.Candidate(
                "1", "2", "3", 3, 3, hash, content, 0.91d, true, null, content,
                "Return policy", 2);
        // 设置按查询、商品范围与当轮检索策略获取知识候选时返回 显式构造的 RetrievalResult 业务基准。
        when(retrieval.retrieve("return policy", null)).thenReturn(new RagKnowledgeRetrievalPort.RetrievalResult(
                1, 7, new RagKnowledgeRetrievalPort.Decision(
                        RagKnowledgeRetrievalPort.DecisionType.ALLOW, List.of(candidate), "matched")));
        // 在模拟依赖被调用时执行回调，精确安排状态变化、异步输出或返回结果。
        doAnswer(invocation -> {
            // 仅抑制模拟泛型对象时产生的编译警告，不改变测试行为。
            @SuppressWarnings("unchecked")
            // 准备从模拟调用捕获的增量事件接收器。
            java.util.function.Consumer<ChatClient.ChatDelta> sink = invocation.getArgument(1);
            // 向真实桥接链路推送模拟模型片段或事件，让后续断言覆盖顺序与终态。
            sink.accept(new ChatClient.ChatDelta("Seven days", false, "", ChatClient.Usage.empty()));
            // 向真实桥接链路推送模拟模型片段或事件，让后续断言覆盖顺序与终态。
            sink.accept(new ChatClient.ChatDelta("", true, "stop", ChatClient.Usage.empty()));
            // 结束模拟的无返回值回调；业务效果通过已经触发的事件或状态断言检查。
            return null;
        // 准备模拟行为：调用聊天模型的流式接口并处理增量输出，不访问真实外部服务。
        }).when(chat).stream(any(), any());

        // 模拟答案完成服务，一致保存消息、追踪事实及引用，隔离外部调用。
        RagAnswerCompletionService completion = mock(RagAnswerCompletionService.class);
        // 创建RAG 生成编排器，连接意图、检索、证据门槛与聊天模型，注入当前测试的模拟协作者。
        RagChatOrchestrationService service = new RagChatOrchestrationService(router, retrieval, prompts, chat,
                conversations, () -> new RagPromptVersion(12L, RagPromptVersion.SHOPPING_RAG_TEMPLATE, 3,
                        "Approved active prompt."), completion, mock(com.example.smartmall.rag.application.GuideConversationOrchestrationService.class));
        // 准备真实事件桥接器，关联状态机与模拟 SSE 传输。
        RagSseEmitterBridge bridge = RagSseEmitterBridge.fromEmitter(mock(SseEmitter.class));
        // 发送模拟 HTTP 请求或经状态校验的 SSE 事件。
        bridge.send(event("01K80000000000000000000031", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "01K80000000000000000000031", "messageId", "01K80000000000000000000032")));
        // 准备本次流要生成或重放的助手消息。
        ChatMessage assistant = message("01K80000000000000000000032");
        // 模拟依赖 token 的返回与失败，隔离外部调用。
        var token = mock(RagStreamExecutionService.CancellationToken.class);

        // 按当前请求执行检索、证据门槛、模型生成及终态编排。
        service.run(new ChatStreamRequest("01K80000000000000000000031", "return policy", null, null),
                new ConversationOwner(42L, null), "01K80000000000000000000033", assistant, token,
                bridge::send, bridge, this::event);

        // 检查调用聊天模型的流式接口并处理增量输出后的结果；接下来的断言核对精确值、顺序或可用性。
        assertThat(bridge.stream().snapshot()).extracting(event -> event.type())
                // 要求前述实际结果逐项且按顺序等于 RagSseEventType.ACCEPTED, RagSseEventType.STATUS, RagSseEventType.RETRIEVAL,。
                .containsExactly(RagSseEventType.ACCEPTED, RagSseEventType.STATUS, RagSseEventType.RETRIEVAL,
                        RagSseEventType.STATUS, RagSseEventType.TOKEN, RagSseEventType.CITATION,
                        RagSseEventType.DONE);
        // 捕获具有明确消息、会话和可选导购版本的请求。
        var request = org.mockito.ArgumentCaptor.forClass(ChatClient.ChatRequest.class);
        // 核对确实调用聊天模型的流式接口并处理增量输出，使用断言中给定的所有者、状态和业务参数。
        verify(chat).stream(request.capture(), any());
        // 检查发送给模型的角色分区消息应包含 "Approved active prompt."。
        assertThat(request.getValue().messages().getFirst().content()).contains("Approved active prompt.");
        // 捕获本轮查询、路由、耗时和终态的追踪事实。
        var trace = org.mockito.ArgumentCaptor.forClass(TraceSnapshot.class);
        // 捕获实际传入的 citations 参数。
        var citations = org.mockito.ArgumentCaptor.forClass(List.class);
        // 核对确实一致保存答案、追踪与引用，使用断言中给定的所有者、状态和业务参数。
        verify(completion).complete(org.mockito.ArgumentMatchers.eq(assistant),
                org.mockito.ArgumentMatchers.eq(new ConversationOwner(42L, null)),
                org.mockito.ArgumentMatchers.eq("Seven days"), trace.capture(), anyList(), citations.capture(), any());
        // 检查活动提示词记录编号应等于 12L。
        assertThat(trace.getValue().promptVersionId()).isEqualTo(12L);
        // 检查消息或追踪最终状态应等于 "COMPLETED"。
        assertThat(trace.getValue().status()).isEqualTo("COMPLETED");
        // 检查捕获到的实际业务参数应数量为 1。
        assertThat(citations.getValue()).hasSize(1);
    }

    @Test
    // 验证无可靠证据时直接结束并返回固定原因，不调用聊天模型。
    void returnsNoEvidenceWithoutCallingChat() {
        // 模拟会话业务服务，负责所有者校验、消息及反馈读写，隔离外部调用。
        RagConversationService conversations = mock(RagConversationService.class);
        // 模拟知识检索端口，支持限定商品及固定当轮检索策略，隔离外部调用。
        RagKnowledgeRetrievalPort retrieval = mock(RagKnowledgeRetrievalPort.class);
        // 模拟聊天模型端口，测试中模拟普通完成及流式输出，隔离外部调用。
        ChatClient chat = mock(ChatClient.class);
        // 设置按查询、商品范围与当轮检索策略获取知识候选时返回 显式构造的 RetrievalResult 业务基准。
        when(retrieval.retrieve("unknown", null)).thenReturn(new RagKnowledgeRetrievalPort.RetrievalResult(
                0, 2, new RagKnowledgeRetrievalPort.Decision(
                        RagKnowledgeRetrievalPort.DecisionType.REFUSED, List.of(), "No evidence")));
        // 创建RAG 生成编排器，连接意图、检索、证据门槛与聊天模型，注入当前测试的模拟协作者。
        RagChatOrchestrationService service = new RagChatOrchestrationService(new RagIntentRouter(), retrieval,
                new RagPromptAssembler(), chat, conversations, RagPromptVersion::fallback,
                mock(RagAnswerCompletionService.class),mock(com.example.smartmall.rag.application.GuideConversationOrchestrationService.class));
        // 准备真实事件桥接器，关联状态机与模拟 SSE 传输。
        RagSseEmitterBridge bridge = RagSseEmitterBridge.fromEmitter(mock(SseEmitter.class));
        // 发送模拟 HTTP 请求或经状态校验的 SSE 事件。
        bridge.send(event("01K80000000000000000000041", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "01K80000000000000000000041", "messageId", "01K80000000000000000000042")));
        // 准备本次流要生成或重放的助手消息。
        ChatMessage assistant = message("01K80000000000000000000042");
        // 按当前请求执行检索、证据门槛、模型生成及终态编排。
        service.run(new ChatStreamRequest("01K80000000000000000000041", "unknown", null, null),
                new ConversationOwner(42L, null), "01K80000000000000000000043", assistant,
                mock(RagStreamExecutionService.CancellationToken.class), bridge::send, bridge, this::event);

        // 检查调用聊天模型的流式接口并处理增量输出后的结果；接下来的断言核对精确值、顺序或可用性。
        assertThat(bridge.stream().snapshot()).extracting(event -> event.type())
                // 要求前述实际结果逐项且按顺序等于 RagSseEventType.ACCEPTED, RagSseEventType.STATUS, RagSseEventType.RETRIEVAL,。
                .containsExactly(RagSseEventType.ACCEPTED, RagSseEventType.STATUS, RagSseEventType.RETRIEVAL,
                        RagSseEventType.STATUS, RagSseEventType.ERROR);
        // 确认聊天模型端口未发生额外交互，证明此路径没有继续下游处理。
        org.mockito.Mockito.verifyNoInteractions(chat);
        // 核对确实按预期旧状态原子转换助手消息状态，使用断言中给定的所有者、状态和业务参数。
        verify(conversations).transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.STREAMING,
                ChatMessageStatus.COMPLETED, "当前没有足够可靠的知识证据回答这个问题。", 0,
                "{\"code\":\"RAG_NO_EVIDENCE\"}");
    }

    // 同一业务断言针对多组故障或模式参数重复执行。
    @ParameterizedTest
    // 枚举本测试要覆盖的状态码、地址或布尔模式。
    @ValueSource(booleans = {false, true})
    // 验证已经输出部分文本后依赖失败仍发送连续序号的单一终止错误，并脱敏失败详情。 参数：quotaFailure 表示是否注入供应商额度耗尽异常。
    void emitsOrderedSanitizedTerminalErrorAfterPartialTokens(boolean quotaFailure) {
        // 准备包含可观察消息状态与可注入故障依赖的测试夹具。
        StreamFixture fixture = allowedStream();
        // 在模拟依赖被调用时执行回调，精确安排状态变化、异步输出或返回结果。
        doAnswer(invocation -> {
            // 准备从模拟调用捕获的增量事件接收器。
            java.util.function.Consumer<ChatClient.ChatDelta> sink = invocation.getArgument(1);
            // 向真实桥接链路推送模拟模型片段或事件，让后续断言覆盖顺序与终态。
            sink.accept(new ChatClient.ChatDelta("Partial", false, "", ChatClient.Usage.empty()));
            // 向真实桥接链路推送模拟模型片段或事件，让后续断言覆盖顺序与终态。
            sink.accept(new ChatClient.ChatDelta(" answer", false, "", ChatClient.Usage.empty()));
            // 参数为额度故障时抛专用异常，其余场景抛普通供应商不可用异常，比较终态重试语义。
            if (quotaFailure) {
                // 抛出当前场景指定的合成故障，验证上层的错误或清理契约。
                throw new ChatProviderQuotaExhaustedException();
            }
            // 抛出当前场景指定的合成故障，验证上层的错误或清理契约。
            throw new ChatProviderUnavailableException("upstream-sensitive-response");
        // 准备模拟行为：按指定输入返回合成业务结果，不访问真实外部服务。
        }).when(fixture.chat()).stream(any(), any());

        fixture.run(mock(RagStreamExecutionService.CancellationToken.class));

        // 准备本轮已经发送的 SSE 有序快照。
        var events = fixture.bridge().stream().snapshot();
        // 检查本轮已经发送的 SSE 有序快照应逐项且按顺序等于。
        assertThat(events).extracting(event -> event.type()).containsExactly(
                RagSseEventType.ACCEPTED, RagSseEventType.STATUS, RagSseEventType.RETRIEVAL,
                RagSseEventType.STATUS, RagSseEventType.TOKEN, RagSseEventType.TOKEN, RagSseEventType.ERROR);
        // 检查本轮已经发送的 SSE 有序快照应逐项且按顺序等于 0L, 1L, 2L, 3L, 4L, 5L, 6L。
        assertThat(events).extracting(event -> event.sequence()).containsExactly(0L, 1L, 2L, 3L, 4L, 5L, 6L);
        // 准备根据额度故障或依赖故障选择的固定错误码。
        String code = quotaFailure ? "CHAT_PROVIDER_QUOTA_EXHAUSTED" : "RAG_DEPENDENCY_UNAVAILABLE";
        // 检查events.getLast().data()应包含键值事实 "code", code。
        assertThat(events.getLast().data()).containsEntry("code", code).containsEntry("retryable", !quotaFailure);
        // 检查events.toString()应不包含 "upstream-sensitive-response"。
        assertThat(events.toString()).doesNotContain("upstream-sensitive-response");
        // 检查SSE 桥接是否已关闭应为真。
        assertThat(fixture.bridge().isClosed()).isTrue();
        // 核对确实按预期旧状态原子转换助手消息状态，使用断言中给定的所有者、状态和业务参数。
        verify(fixture.conversations()).transitionAssistantMessage(fixture.assistant().messageNo(),
                ChatMessageStatus.STREAMING, ChatMessageStatus.FAILED,
                "Assistant dependencies are temporarily unavailable.", 0, "{\"code\":\"" + code + "\"}");
    }

    @Test
    // 验证模型返回空答案时只发送错误终态，不能伪装为正常完成。
    void rejectsEmptyProviderCompletionWithoutEmittingDone() {
        // 准备包含可观察消息状态与可注入故障依赖的测试夹具。
        StreamFixture fixture = allowedStream();

        fixture.run(mock(RagStreamExecutionService.CancellationToken.class));

        // 检查fixture.bridge().stream().snapshot()应逐项且按顺序等于。
        assertThat(fixture.bridge().stream().snapshot()).extracting(event -> event.type()).containsExactly(
                RagSseEventType.ACCEPTED, RagSseEventType.STATUS, RagSseEventType.RETRIEVAL,
                RagSseEventType.STATUS, RagSseEventType.ERROR);
        // 检查SSE 桥接是否已关闭应为真。
        assertThat(fixture.bridge().isClosed()).isTrue();
    }

    @Test
    // 验证每日预算上限发送固定且不可立即重试的终止错误，并将消息标为失败。
    void dailyCallLimitEmitsFixedTerminalErrorWithoutImmediateRetry() {
        // 准备包含可观察消息状态与可注入故障依赖的测试夹具。
        StreamFixture fixture = allowedStream();
        // 注入依赖故障，验证此业务环节失败时不会泄漏细节或继续错误读写。
        org.mockito.Mockito.doThrow(new com.example.smartmall.shared.error.RateLimitException(3600))
                // 把上述模拟返回或回调绑定到指定依赖调用。
                .when(fixture.chat()).stream(any(), any());
        fixture.run(mock(RagStreamExecutionService.CancellationToken.class));
        // 准备事件序列的最后一个终止事件。
        var terminal = fixture.bridge().stream().snapshot().getLast();
        // 检查事件或证据决策类型应等于 RagSseEventType.ERROR。
        assertThat(terminal.type()).isEqualTo(RagSseEventType.ERROR);
        // 检查terminal.data()应包含键值事实 "code", "MODEL_DAILY_CALL_LIMIT"。
        assertThat(terminal.data()).containsEntry("code", "MODEL_DAILY_CALL_LIMIT")
                // 要求前述实际结果包含键值事实 "retryable", false。
                .containsEntry("retryable", false);
        // 检查SSE 桥接是否已关闭应为真。
        assertThat(fixture.bridge().isClosed()).isTrue();
        // 核对确实按预期旧状态原子转换助手消息状态，使用断言中给定的所有者、状态和业务参数。
        verify(fixture.conversations()).transitionAssistantMessage(fixture.assistant().messageNo(),
                ChatMessageStatus.STREAMING, ChatMessageStatus.FAILED,
                "Today's model call limit has been reached. Please use ordinary search.", 0,
                "{\"code\":\"MODEL_DAILY_CALL_LIMIT\"}");
    }

    @Test
    // 验证模型返回的瞬间发生取消时不能把已输出片段保存成完整答案。
    void cancellationAtProviderReturnCannotCompletePartialAnswer() {
        // 准备包含可观察消息状态与可注入故障依赖的测试夹具。
        StreamFixture fixture = allowedStream();
        // 模拟依赖 token 的返回与失败，隔离外部调用。
        var token = mock(RagStreamExecutionService.CancellationToken.class);
        // 准备模拟取消检查的共享标记。
        var cancelled = new java.util.concurrent.atomic.AtomicBoolean();
        // 在模拟依赖被调用时执行回调，精确安排状态变化、异步输出或返回结果。
        doAnswer(invocation -> {
            // 一旦模拟取消标记为真就抛取消异常，禁止生成结果进入正常完成路径。
            if (cancelled.get()) {
                // 主动模拟取消，让被测流程证明不会继续生成或返回旧结果。
                throw new java.util.concurrent.CancellationException("cancelled");
            }
            // 结束模拟的无返回值回调；业务效果通过已经触发的事件或状态断言检查。
            return null;
        // 准备模拟行为：检查取消标记并及时停止后续生成工作，不访问真实外部服务。
        }).when(token).throwIfCancelled();
        // 在模拟依赖被调用时执行回调，精确安排状态变化、异步输出或返回结果。
        doAnswer(invocation -> {
            // 准备从模拟调用捕获的增量事件接收器。
            java.util.function.Consumer<ChatClient.ChatDelta> sink = invocation.getArgument(1);
            // 向真实桥接链路推送模拟模型片段或事件，让后续断言覆盖顺序与终态。
            sink.accept(new ChatClient.ChatDelta("Partial", false, "", ChatClient.Usage.empty()));
            // 在供应商已发送部分文本后设置取消标记，阻止保存完整答案。
            cancelled.set(true);
            // 结束模拟的无返回值回调；业务效果通过已经触发的事件或状态断言检查。
            return null;
        // 准备模拟行为：按指定输入返回合成业务结果，不访问真实外部服务。
        }).when(fixture.chat()).stream(any(), any());

        // 验证当前代码中的非法输入或失败调用必须抛出异常；后续链式断言核对类型和业务错误码。
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> fixture.run(token))
                // 要求前述实际结果异常类型为 java.util.concurrent.CancellationException.class。
                .isInstanceOf(java.util.concurrent.CancellationException.class);

        // 核对确实按预期旧状态原子转换助手消息状态，使用断言中给定的所有者、状态和业务参数。
        verify(fixture.conversations()).transitionAssistantMessage(fixture.assistant().messageNo(),
                ChatMessageStatus.STREAMING, ChatMessageStatus.CANCELLED, "", 0, null);
        // 验证此路径绝不调用这些下游协作者，阻止未授权或失效请求继续处理。
        verify(fixture.completion(), never()).complete(any(), any(), any(), any(), anyList(), anyList(), any());
        // 检查fixture.bridge().stream().snapshot()；接下来的断言核对精确值、顺序或可用性。
        assertThat(fixture.bridge().stream().snapshot()).extracting(event -> event.type())
                // 要求前述实际结果不包含 RagSseEventType.DONE, RagSseEventType.ERROR。
                .doesNotContain(RagSseEventType.DONE, RagSseEventType.ERROR);
    }

    // 准备可通过证据门槛的完整编排夹具，让各用例单独注入模型失败或取消。
    private StreamFixture allowedStream() {
        // 模拟会话业务服务，负责所有者校验、消息及反馈读写，隔离外部调用。
        RagConversationService conversations = mock(RagConversationService.class);
        // 模拟知识检索端口，支持限定商品及固定当轮检索策略，隔离外部调用。
        RagKnowledgeRetrievalPort retrieval = mock(RagKnowledgeRetrievalPort.class);
        // 模拟聊天模型端口，测试中模拟普通完成及流式输出，隔离外部调用。
        ChatClient chat = mock(ChatClient.class);
        // 准备绑定来源、片段与得分的检索证据。
        var candidate = new RagKnowledgeRetrievalPort.Candidate("1", "2", "3", 3, 3,
                "0".repeat(64), "Seven days return policy", 0.91d, true);
        // 设置按查询、商品范围与当轮检索策略获取知识候选时返回 显式构造的 RetrievalResult 业务基准。
        when(retrieval.retrieve("return policy", null)).thenReturn(new RagKnowledgeRetrievalPort.RetrievalResult(
                1, 7, new RagKnowledgeRetrievalPort.Decision(
                        RagKnowledgeRetrievalPort.DecisionType.ALLOW, List.of(candidate), "matched")));
        // 模拟答案完成服务，一致保存消息、追踪事实及引用，隔离外部调用。
        var completion = mock(RagAnswerCompletionService.class);
        // 创建RAG 生成编排器，连接意图、检索、证据门槛与聊天模型，注入当前测试的模拟协作者。
        var service = new RagChatOrchestrationService(new RagIntentRouter(), retrieval,
                new RagPromptAssembler(), chat, conversations, RagPromptVersion::fallback, completion,mock(com.example.smartmall.rag.application.GuideConversationOrchestrationService.class));
        // 准备真实事件桥接器，关联状态机与模拟 SSE 传输。
        var bridge = RagSseEmitterBridge.fromEmitter(mock(SseEmitter.class));
        // 准备本次流要生成或重放的助手消息。
        ChatMessage assistant = message("01K80000000000000000000032");
        // 发送模拟 HTTP 请求或经状态校验的 SSE 事件。
        bridge.send(event("01K80000000000000000000033", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "01K80000000000000000000031", "messageId", assistant.messageNo())));
        // 返回本辅助方法构造或捕获的业务结果，供调用方断言使用。
        return new StreamFixture(service, chat, conversations, assistant, bridge, completion);
    }

    private record StreamFixture(RagChatOrchestrationService service, ChatClient chat,
            RagConversationService conversations, ChatMessage assistant, RagSseEmitterBridge bridge,
            RagAnswerCompletionService completion) {
        // 运行当前场景的编排并返回事件或结果；显式传入计划或取消令牌以复用准备步骤。 参数：token 表示模拟取消令牌或游客 Cookie 值。
        void run(RagStreamExecutionService.CancellationToken token) {
            // 按当前请求执行检索、证据门槛、模型生成及终态编排。
            service.run(new ChatStreamRequest("01K80000000000000000000031", "return policy", null, null),
                    new ConversationOwner(42L, null), "01K80000000000000000000033", assistant, token,
                    bridge::send, bridge, (trace, type, sequence, data) ->
                            new com.example.smartmall.rag.domain.RagSseEvent(
                                    String.format("01K80000000000000000000%03d", sequence + 50),
                                    type, sequence, trace, data));
        }
    }

    // 构造指定编号、发送者与状态的合成聊天消息，不访问真实消息仓储。 参数：messageNo 表示消息的合法公开编号。
    private ChatMessage message(String messageNo) {
        // 返回发送者与生成状态固定的合成消息，字段由本辅助方法参数和固定测试基准提供。
        return new ChatMessage(1L, messageNo, 2L, 1, ChatSenderType.ASSISTANT, null, "", ChatMessageStatus.STREAMING,
                "01K80000000000000000000033", 0, null, LocalDateTime.now());
    }

    private com.example.smartmall.rag.domain.RagSseEvent event(String traceId, RagSseEventType type,
            long sequence, Map<String, Object> data) {
        // 返回本辅助方法构造或捕获的业务结果，供调用方断言使用。
        return new com.example.smartmall.rag.domain.RagSseEvent(
                String.format("01K80000000000000000000%03d", sequence + 50), type, sequence, traceId, data);
    }
}
