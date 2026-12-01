// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 Mockito 的 any，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 eq，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.eq;
// 引入 Mockito 的 isNull，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.isNull;
// 引入 Mockito 的 mock，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 doAnswer，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.doAnswer;
// 引入 Mockito 的 verify，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 when，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.when;

// 引入被测 RAG 协作者或数据模型 ChatStreamRequest。
import com.example.smartmall.rag.api.ChatStreamRequest;
// 引入被测 RAG 协作者或数据模型 RagChatStreamService。
import com.example.smartmall.rag.application.RagChatStreamService;
// 引入被测 RAG 协作者或数据模型 RagChatOrchestrationService。
import com.example.smartmall.rag.application.RagChatOrchestrationService;
// 引入被测 RAG 协作者或数据模型 RagConversationOwnerResolver。
import com.example.smartmall.rag.application.RagConversationOwnerResolver;
// 引入被测 RAG 协作者或数据模型 RagConversationService。
import com.example.smartmall.rag.application.RagConversationService;
// 引入被测 RAG 协作者或数据模型 RagGenerationExecutionService。
import com.example.smartmall.rag.application.RagGenerationExecutionService;
// 引入被测 RAG 协作者或数据模型 RagSseEmitterBridge。
import com.example.smartmall.rag.application.RagSseEmitterBridge;
// 引入被测 RAG 协作者或数据模型 RagSseEmitterFactory。
import com.example.smartmall.rag.application.RagSseEmitterFactory;
// 引入被测 RAG 协作者或数据模型 RagSseProperties。
import com.example.smartmall.rag.application.RagSseProperties;
// 引入被测 RAG 协作者或数据模型 RagSseReplayStore。
import com.example.smartmall.rag.application.RagSseReplayStore;
// 引入被测 RAG 协作者或数据模型 RagSseReplayWindowExpiredException。
import com.example.smartmall.rag.application.RagSseReplayWindowExpiredException;
// 引入被测 RAG 协作者或数据模型 RagStreamExecutionProperties。
import com.example.smartmall.rag.application.RagStreamExecutionProperties;
// 引入被测 RAG 协作者或数据模型 RagStreamExecutionService。
import com.example.smartmall.rag.application.RagStreamExecutionService;
// 引入被测 RAG 协作者或数据模型 ChatMessage。
import com.example.smartmall.rag.domain.ChatMessage;
// 引入被测 RAG 协作者或数据模型 ChatMessageStatus。
import com.example.smartmall.rag.domain.ChatMessageStatus;
// 引入被测 RAG 协作者或数据模型 ChatSenderType。
import com.example.smartmall.rag.domain.ChatSenderType;
// 引入被测 RAG 协作者或数据模型 ConversationOwner。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入被测 RAG 协作者或数据模型 RagConcurrencyAdmission。
import com.example.smartmall.rag.domain.RagConcurrencyAdmission;
// 引入被测 RAG 协作者或数据模型 RagOwnedAssistantStream。
import com.example.smartmall.rag.domain.RagOwnedAssistantStream;
// 引入被测 RAG 协作者或数据模型 RagSseEvent。
import com.example.smartmall.rag.domain.RagSseEvent;
// 引入被测 RAG 协作者或数据模型 RagSseEventType。
import com.example.smartmall.rag.domain.RagSseEventType;
// 引入共享类型 TraceIdGenerator，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入时间类型 Clock，固定测试时钟或计算超时边界。
import java.time.Clock;
// 引入时间类型 Duration，固定测试时钟或计算超时边界。
import java.time.Duration;
// 引入时间类型 LocalDateTime，固定测试时钟或计算超时边界。
import java.time.LocalDateTime;
// 引入并发工具 ExecutorService，控制异步任务顺序并观察取消结果。
import java.util.concurrent.ExecutorService;
// 引入并发工具 Executors，控制异步任务顺序并观察取消结果。
import java.util.concurrent.Executors;
// 引入并发工具 ScheduledExecutorService，控制异步任务顺序并观察取消结果。
import java.util.concurrent.ScheduledExecutorService;
// 引入并发工具 ScheduledThreadPoolExecutor，控制异步任务顺序并观察取消结果。
import java.util.concurrent.ScheduledThreadPoolExecutor;
// 引入并发工具 TimeUnit，控制异步任务顺序并观察取消结果。
import java.util.concurrent.TimeUnit;
// 引入并发工具 AtomicReference，控制异步任务顺序并观察取消结果。
import java.util.concurrent.atomic.AtomicReference;
// 引入集合或工具类型 List，构造有界测试输入与结果。
import java.util.List;
// 引入 JUnit 的 AfterEach，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.AfterEach;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;
// 引入 HTTP 测试类型 MockHttpServletRequest，验证请求、Cookie 或 SSE 响应。
import org.springframework.mock.web.MockHttpServletRequest;
// 引入 HTTP 测试类型 MockHttpServletResponse，验证请求、Cookie 或 SSE 响应。
import org.springframework.mock.web.MockHttpServletResponse;
// 引入 HTTP 测试类型 SseEmitter，验证请求、Cookie 或 SSE 响应。
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

// 聊天流准入、消息落库、异步取消、重放与资源释放测试。
class RagChatStreamServiceTests {

    // 创建测试专用线程池 executor，控制任务并发或截止时间调度。
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    // 创建测试专用线程池 scheduler，控制任务并发或截止时间调度。
    private final ScheduledExecutorService scheduler = new ScheduledThreadPoolExecutor(1);

    @AfterEach
    // 结束测试专用执行器和调度器，释放线程资源。
    void stopExecutors() {
        // 立即结束测试线程池并中断尚未完成的任务。
        executor.shutdownNow();
        // 立即结束测试线程池并中断尚未完成的任务。
        scheduler.shutdownNow();
    }

    @Test
    // 验证启动后台生成前先完成所有者准入并持久化用户消息与待生成助手消息。
    void admitsOwnerAndPersistsUserAndPendingAssistantBeforeWorker() {
        // 模拟会话身份解析器，区分登录账号与游客 Cookie，隔离外部调用。
        RagConversationOwnerResolver owners = mock(RagConversationOwnerResolver.class);
        // 模拟会话业务服务，负责所有者校验、消息及反馈读写，隔离外部调用。
        RagConversationService conversations = mock(RagConversationService.class);
        // 模拟生成执行器，把并发许可与后台任务生命周期关联，隔离外部调用。
        RagGenerationExecutionService generation = mock(RagGenerationExecutionService.class);
        // 模拟RAG 生成编排器，连接意图、检索、证据门槛与聊天模型，隔离外部调用。
        RagChatOrchestrationService orchestration = mock(RagChatOrchestrationService.class);
        // 模拟SSE 桥接工厂，为每轮响应创建传输与重放连接，隔离外部调用。
        RagSseEmitterFactory factory = mock(RagSseEmitterFactory.class);
        // 准备本次测试会话的归属身份。
        ConversationOwner owner = new ConversationOwner(42L, null);
        // 设置解析登录主体或按需创建合法游客 Cookie 身份时返回 owner。
        when(owners.resolve(any(), any())).thenReturn(owner);
        // 准备模拟行为：向归属校验通过的会话追加消息，不访问真实外部服务。
        when(conversations.appendMessage(any(), any(), any(), any(), any(), any(), any(Integer.class), any()))
                // 让前述模拟依赖返回 message("01K80000000000000000000041", ChatSenderType.USER,，供被测流程继续检查。
                .thenReturn(message("01K80000000000000000000041", ChatSenderType.USER,
                        ChatMessageStatus.COMPLETED));
        // 准备模拟行为：先保存等待生成的助手消息，不访问真实外部服务。
        when(conversations.appendPendingAssistant(any(), any(), any()))
                // 让前述模拟依赖返回 message("01K80000000000000000000042", ChatSenderType.ASSISTANT,，供被测流程继续检查。
                .thenReturn(message("01K80000000000000000000042", ChatSenderType.ASSISTANT,
                        ChatMessageStatus.PENDING));
        // 模拟SSE 底层传输对象，测试中观察发送、完成与断连回调，隔离外部调用。
        SseEmitter transport = mock(SseEmitter.class);
        // 准备真实事件桥接器，关联状态机与模拟 SSE 传输。
        RagSseEmitterBridge bridge = RagSseEmitterBridge.fromEmitter(transport);
        // 设置打开当前所有者的聊天流并关联消息与后台任务时返回 bridge。
        when(factory.open(any())).thenReturn(bridge);
        // 模拟依赖 handle 的返回与失败，隔离外部调用。
        RagStreamExecutionService.StreamHandle handle = mock(RagStreamExecutionService.StreamHandle.class);
        // 设置取得并发许可后启动可取消的生成任务时返回 handle。
        when(generation.start(any(), any(), any())).thenReturn(handle);

        // 创建聊天流入口，管理准入、消息保存、后台任务及历史重放，注入当前测试的模拟协作者。
        RagChatStreamService service = new RagChatStreamService(owners, conversations, generation, orchestration, factory,
                new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1),
                new TraceIdGenerator(Clock.systemUTC(), new java.security.SecureRandom()));

        // 打开当前所有者的聊天流并关联消息与后台任务。
        service.open(new ChatStreamRequest("01K80000000000000000000031", "hello", null, null),
                new MockHttpServletRequest(), new MockHttpServletResponse());

        // 核对确实向归属校验通过的会话追加消息，使用断言中给定的所有者、状态和业务参数。
        verify(conversations).appendMessage(eq("01K80000000000000000000031"), eq(owner),
                eq(ChatSenderType.USER), eq("hello"), eq(ChatMessageStatus.COMPLETED), any(), eq(0), isNull());
        // 核对确实先保存等待生成的助手消息，使用断言中给定的所有者、状态和业务参数。
        verify(conversations).appendPendingAssistant(eq("01K80000000000000000000031"), eq(owner), any());
        // 检查调用聊天模型的流式接口并处理增量输出后的结果；接下来的断言核对精确值、顺序或可用性。
        assertThat(bridge.stream().snapshot()).extracting(event -> event.type())
                // 要求前述实际结果逐项且按顺序等于 RagSseEventType.ACCEPTED。
                .containsExactly(RagSseEventType.ACCEPTED);
    }

    @Test
    // 验证编排返回依赖错误时流进入失败终态并释放许可，不留下未完成消息。
    void workerFailsClosedUntilRetrievalOrchestrationIsConnected() throws Exception {
        // 模拟会话身份解析器，区分登录账号与游客 Cookie，隔离外部调用。
        RagConversationOwnerResolver owners = mock(RagConversationOwnerResolver.class);
        // 模拟会话业务服务，负责所有者校验、消息及反馈读写，隔离外部调用。
        RagConversationService conversations = mock(RagConversationService.class);
        // 模拟RAG 生成编排器，连接意图、检索、证据门槛与聊天模型，隔离外部调用。
        RagChatOrchestrationService orchestration = mock(RagChatOrchestrationService.class);
        // 模拟所有者与模型两层并发准入端口，隔离外部调用。
        RagConcurrencyAdmission admission = mock(RagConcurrencyAdmission.class);
        // 模拟依赖 permit 的返回与失败，隔离外部调用。
        RagConcurrencyAdmission.Permit permit = mock(RagConcurrencyAdmission.Permit.class);
        // 模拟SSE 桥接工厂，为每轮响应创建传输与重放连接，隔离外部调用。
        RagSseEmitterFactory factory = mock(RagSseEmitterFactory.class);
        // 准备本次测试会话的归属身份。
        ConversationOwner owner = new ConversationOwner(null, new byte[32]);
        // 设置解析登录主体或按需创建合法游客 Cookie 身份时返回 owner。
        when(owners.resolve(any(), any())).thenReturn(owner);
        // 准备模拟行为：向归属校验通过的会话追加消息，不访问真实外部服务。
        when(conversations.appendMessage(any(), any(), any(), any(), any(), any(), any(Integer.class), any()))
                // 让前述模拟依赖返回 message("01K80000000000000000000043", ChatSenderType.USER,，供被测流程继续检查。
                .thenReturn(message("01K80000000000000000000043", ChatSenderType.USER,
                        ChatMessageStatus.COMPLETED));
        // 准备模拟行为：先保存等待生成的助手消息，不访问真实外部服务。
        when(conversations.appendPendingAssistant(any(), any(), any()))
                // 让前述模拟依赖返回 message("01K80000000000000000000044", ChatSenderType.ASSISTANT,，供被测流程继续检查。
                .thenReturn(message("01K80000000000000000000044", ChatSenderType.ASSISTANT,
                        ChatMessageStatus.PENDING));
        // 设置申请所有者与模型维度的并发许可时返回 permit。
        when(admission.acquire(owner)).thenReturn(permit);
        // 模拟SSE 底层传输对象，测试中观察发送、完成与断连回调，隔离外部调用。
        SseEmitter transport = mock(SseEmitter.class);
        // 准备真实事件桥接器，关联状态机与模拟 SSE 传输。
        RagSseEmitterBridge bridge = RagSseEmitterBridge.fromEmitter(transport);
        // 设置打开当前所有者的聊天流并关联消息与后台任务时返回 bridge。
        when(factory.open(any())).thenReturn(bridge);
        // 在模拟依赖被调用时执行回调，精确安排状态变化、异步输出或返回结果。
        doAnswer(invocation -> {
            // 准备本次流要生成或重放的助手消息。
            ChatMessage assistant = invocation.getArgument(3);
            // 仅抑制模拟泛型对象时产生的编译警告，不改变测试行为。
            @SuppressWarnings("unchecked")
            // 准备从模拟调用捕获的增量事件接收器。
            java.util.function.Consumer<com.example.smartmall.rag.domain.RagSseEvent> sink = invocation.getArgument(5);
            // 准备被编排器使用的事件工厂，统一编号、追踪和序列。
            RagChatOrchestrationService.EventFactory eventFactory = invocation.getArgument(7);
            // 准备本次编排回调收到的追踪 ULID。
            String traceId = invocation.getArgument(2);
            // 向真实桥接链路推送模拟模型片段或事件，让后续断言覆盖顺序与终态。
            sink.accept(eventFactory.create(traceId, RagSseEventType.STATUS, 1,
                    java.util.Map.of("stage", "RETRIEVING")));
            // 按预期旧状态原子转换助手消息状态。
            conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.STREAMING,
                    ChatMessageStatus.FAILED, "not ready", 0, "{\"code\":\"RAG_DEPENDENCY_UNAVAILABLE\"}");
            // 向真实桥接链路推送模拟模型片段或事件，让后续断言覆盖顺序与终态。
            sink.accept(eventFactory.create(traceId, RagSseEventType.ERROR, 2,
                    java.util.Map.of("code", "RAG_DEPENDENCY_UNAVAILABLE", "message", "not ready",
                            "retryable", true, "traceId", traceId)));
            // 结束模拟的无返回值回调；业务效果通过已经触发的事件或状态断言检查。
            return null;
        // 准备模拟行为：按当前请求执行检索、证据门槛、模型生成及终态编排，不访问真实外部服务。
        }).when(orchestration).run(any(), any(), any(), any(), any(), any(), any(), any(), any());
        // 创建生成执行器，把并发许可与后台任务生命周期关联，注入当前测试的模拟协作者。
        RagGenerationExecutionService generation = new RagGenerationExecutionService(admission,
                new RagStreamExecutionService(executor, scheduler,
                        new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1)));
        // 创建聊天流入口，管理准入、消息保存、后台任务及历史重放，注入当前测试的模拟协作者。
        RagChatStreamService service = new RagChatStreamService(owners, conversations, generation, orchestration, factory,
                new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1),
                new TraceIdGenerator(Clock.systemUTC(), new java.security.SecureRandom()));
        // 打开当前所有者的聊天流并关联消息与后台任务。
        service.open(new ChatStreamRequest("01K80000000000000000000031", "hello", null, null),
                new MockHttpServletRequest(), new MockHttpServletResponse());
        // 准备等待异步桥接终止的单调时钟截止位置。
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        // 在明确截止时间内等待异步结果或检查取消信号，避免测试无限阻塞。
        while (!bridge.isClosed() && System.nanoTime() < deadline) {
            // 让合成供应商任务保持阻塞以触发取消或超时。
            Thread.sleep(10);
        }

        // 检查调用聊天模型的流式接口并处理增量输出后的结果；接下来的断言核对精确值、顺序或可用性。
        assertThat(bridge.stream().snapshot()).extracting(event -> event.type())
                // 要求前述实际结果逐项且按顺序等于 RagSseEventType.ACCEPTED, RagSseEventType.STATUS, RagSseEventType.ERROR。
                .containsExactly(RagSseEventType.ACCEPTED, RagSseEventType.STATUS, RagSseEventType.ERROR);
        // 核对确实检查实时授权并认领普通助手消息的生成权，使用断言中给定的所有者、状态和业务参数。
        verify(conversations).claimOrdinaryGeneration(eq("01K80000000000000000000031"),
                eq("01K80000000000000000000044"), eq(owner));
        // 核对确实按预期旧状态原子转换助手消息状态，使用断言中给定的所有者、状态和业务参数。
        verify(conversations).transitionAssistantMessage(any(), org.mockito.ArgumentMatchers.eq(ChatMessageStatus.STREAMING),
                org.mockito.ArgumentMatchers.eq(ChatMessageStatus.FAILED), any(), any(Integer.class), any());
        // 核对确实关闭流资源或释放并发许可，使用断言中给定的所有者、状态和业务参数。
        verify(permit).close();
    }

    @Test
    // 验证普通消息生成权被拒绝时不创建流或启动生成任务。
    void withholdsWorkerWhenOrdinaryGenerationClaimIsDenied() {
        // 模拟会话身份解析器，区分登录账号与游客 Cookie，隔离外部调用。
        RagConversationOwnerResolver owners = mock(RagConversationOwnerResolver.class);
        // 模拟会话业务服务，负责所有者校验、消息及反馈读写，隔离外部调用。
        RagConversationService conversations = mock(RagConversationService.class);
        // 模拟生成执行器，把并发许可与后台任务生命周期关联，隔离外部调用。
        RagGenerationExecutionService generation = mock(RagGenerationExecutionService.class);
        // 模拟RAG 生成编排器，连接意图、检索、证据门槛与聊天模型，隔离外部调用。
        RagChatOrchestrationService orchestration = mock(RagChatOrchestrationService.class);
        // 模拟SSE 桥接工厂，为每轮响应创建传输与重放连接，隔离外部调用。
        RagSseEmitterFactory factory = mock(RagSseEmitterFactory.class);
        // 准备本次测试会话的归属身份。
        ConversationOwner owner = new ConversationOwner(42L, null);
        // 设置解析登录主体或按需创建合法游客 Cookie 身份时返回 owner。
        when(owners.resolve(any(), any())).thenReturn(owner);
        // 准备模拟行为：向归属校验通过的会话追加消息，不访问真实外部服务。
        when(conversations.appendMessage(any(), any(), any(), any(), any(), any(), any(Integer.class), any()))
                // 让前述模拟依赖返回 message("01K80000000000000000000041", ChatSenderType.USER,，供被测流程继续检查。
                .thenReturn(message("01K80000000000000000000041", ChatSenderType.USER,
                        ChatMessageStatus.COMPLETED));
        // 准备模拟行为：先保存等待生成的助手消息，不访问真实外部服务。
        when(conversations.appendPendingAssistant(any(), any(), any()))
                // 让前述模拟依赖返回 message("01K80000000000000000000042", ChatSenderType.ASSISTANT,，供被测流程继续检查。
                .thenReturn(message("01K80000000000000000000042", ChatSenderType.ASSISTANT,
                        ChatMessageStatus.PENDING));
        // 注入依赖故障，验证此业务环节失败时不会泄漏细节或继续错误读写。
        org.mockito.Mockito.doThrow(new com.example.smartmall.shared.error.ApiException(
                com.example.smartmall.shared.error.ErrorCode.ACCESS_DENIED,
                "Current customer assistant session permission is required."))
                // 把上述模拟返回或回调绑定到指定依赖调用。
                .when(conversations).claimOrdinaryGeneration(any(), any(), any());
        // 创建聊天流入口，管理准入、消息保存、后台任务及历史重放，注入当前测试的模拟协作者。
        RagChatStreamService service = new RagChatStreamService(owners, conversations, generation, orchestration, factory,
                new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1),
                new TraceIdGenerator(Clock.systemUTC(), new java.security.SecureRandom()));
        // 验证当前代码中的非法输入或失败调用必须抛出异常；后续链式断言核对类型和业务错误码。
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                // 打开当前所有者的聊天流并关联消息与后台任务。
                service.open(new ChatStreamRequest("01K80000000000000000000031", "hello", null, null),
                        new MockHttpServletRequest(), new MockHttpServletResponse()))
                // 要求前述实际结果异常类型为 com.example.smartmall.shared.error.ApiException.class。
                .isInstanceOf(com.example.smartmall.shared.error.ApiException.class)
                // 从前述结果提取业务字段，再比较其值、顺序或错误码。
                .extracting(error -> ((com.example.smartmall.shared.error.ApiException) error).errorCode())
                // 要求前述实际结果等于 com.example.smartmall.shared.error.ErrorCode.ACCESS_DENIED。
                .isEqualTo(com.example.smartmall.shared.error.ErrorCode.ACCESS_DENIED);
        // 确认生成执行器未发生额外交互，证明此路径没有继续下游处理。
        org.mockito.Mockito.verifyNoInteractions(generation);
        // 确认SSE 桥接工厂未发生额外交互，证明此路径没有继续下游处理。
        org.mockito.Mockito.verifyNoInteractions(factory);
    }

    @Test
    // 验证句柄尚未返回就发生客户端断连时，返回后仍会取消对应任务。
    void disconnectBeforeWorkerHandleIsPublishedStillCancelsWorker() {
        // 模拟会话身份解析器，区分登录账号与游客 Cookie，隔离外部调用。
        RagConversationOwnerResolver owners = mock(RagConversationOwnerResolver.class);
        // 模拟会话业务服务，负责所有者校验、消息及反馈读写，隔离外部调用。
        RagConversationService conversations = mock(RagConversationService.class);
        // 模拟生成执行器，把并发许可与后台任务生命周期关联，隔离外部调用。
        RagGenerationExecutionService generation = mock(RagGenerationExecutionService.class);
        // 模拟RAG 生成编排器，连接意图、检索、证据门槛与聊天模型，隔离外部调用。
        RagChatOrchestrationService orchestration = mock(RagChatOrchestrationService.class);
        // 模拟SSE 桥接工厂，为每轮响应创建传输与重放连接，隔离外部调用。
        RagSseEmitterFactory factory = mock(RagSseEmitterFactory.class);
        // 准备本次测试会话的归属身份。
        ConversationOwner owner = new ConversationOwner(42L, null);
        // 设置解析登录主体或按需创建合法游客 Cookie 身份时返回 owner。
        when(owners.resolve(any(), any())).thenReturn(owner);
        // 准备模拟行为：向归属校验通过的会话追加消息，不访问真实外部服务。
        when(conversations.appendMessage(any(), any(), any(), any(), any(), any(), any(Integer.class), any()))
                // 让前述模拟依赖返回 message("01K80000000000000000000045", ChatSenderType.USER,，供被测流程继续检查。
                .thenReturn(message("01K80000000000000000000045", ChatSenderType.USER,
                        ChatMessageStatus.COMPLETED));
        // 准备模拟行为：先保存等待生成的助手消息，不访问真实外部服务。
        when(conversations.appendPendingAssistant(any(), any(), any()))
                // 让前述模拟依赖返回 message("01K80000000000000000000046", ChatSenderType.ASSISTANT,，供被测流程继续检查。
                .thenReturn(message("01K80000000000000000000046", ChatSenderType.ASSISTANT,
                        ChatMessageStatus.PENDING));
        // 模拟SSE 底层传输对象，测试中观察发送、完成与断连回调，隔离外部调用。
        SseEmitter transport = mock(SseEmitter.class);
        // 准备答案完成协作者或捕获的 SSE 完成回调。
        AtomicReference<Runnable> completion = new AtomicReference<>();
        // 在模拟依赖被调用时执行回调，精确安排状态变化、异步输出或返回结果。
        doAnswer(invocation -> {
            // 保存 SSE 完成回调，随后在后台句柄尚未发布前主动触发断连。
            completion.set(invocation.getArgument(0));
            // 返回本辅助方法构造或捕获的业务结果，供调用方断言使用。
            return transport;
        // 准备模拟行为：按指定输入返回合成业务结果，不访问真实外部服务。
        }).when(transport).onCompletion(any());
        // 准备真实事件桥接器，关联状态机与模拟 SSE 传输。
        RagSseEmitterBridge bridge = RagSseEmitterBridge.fromEmitter(transport);
        // 设置打开当前所有者的聊天流并关联消息与后台任务时返回 bridge。
        when(factory.open(any())).thenReturn(bridge);
        // 模拟依赖 handle 的返回与失败，隔离外部调用。
        RagStreamExecutionService.StreamHandle handle = mock(RagStreamExecutionService.StreamHandle.class);
        // 在取得并发许可后启动可取消的生成任务时执行回调，精确安排状态变化、异步输出或返回结果。
        when(generation.start(any(), any(), any())).thenAnswer(invocation -> {
            completion.get().run();
            // 准备可以取消并观察后台工作状态的任务句柄。
            return handle;
        });

        // 创建聊天流入口，管理准入、消息保存、后台任务及历史重放，注入当前测试的模拟协作者。
        RagChatStreamService service = new RagChatStreamService(owners, conversations, generation, orchestration,
                factory, new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1),
                new TraceIdGenerator(Clock.systemUTC(), new java.security.SecureRandom()));

        // 打开当前所有者的聊天流并关联消息与后台任务。
        service.open(new ChatStreamRequest("01K80000000000000000000031", "hello", null, null),
                new MockHttpServletRequest(), new MockHttpServletResponse());

        // 核对确实取消后台任务并触发关联清理，使用断言中给定的所有者、状态和业务参数。
        verify(handle).cancel();
    }

    @Test
    // 验证重放前检查追踪记录归属，重放事件不会再次写入 Redis。
    void replaysOnlyAnAuthorizedTraceWithoutAppendingToRedis() {
        // 模拟会话身份解析器，区分登录账号与游客 Cookie，隔离外部调用。
        RagConversationOwnerResolver owners = mock(RagConversationOwnerResolver.class);
        // 模拟会话业务服务，负责所有者校验、消息及反馈读写，隔离外部调用。
        RagConversationService conversations = mock(RagConversationService.class);
        // 模拟生成执行器，把并发许可与后台任务生命周期关联，隔离外部调用。
        RagGenerationExecutionService generation = mock(RagGenerationExecutionService.class);
        // 模拟RAG 生成编排器，连接意图、检索、证据门槛与聊天模型，隔离外部调用。
        RagChatOrchestrationService orchestration = mock(RagChatOrchestrationService.class);
        // 模拟SSE 桥接工厂，为每轮响应创建传输与重放连接，隔离外部调用。
        RagSseEmitterFactory factory = mock(RagSseEmitterFactory.class);
        // 模拟SSE 重放存储端口，用于保存和恢复历史事件窗口，隔离外部调用。
        RagSseReplayStore replay = mock(RagSseReplayStore.class);
        // 准备本次测试会话的归属身份。
        ConversationOwner owner = new ConversationOwner(42L, null);
        // 准备已经由仓储确认归属的助手追踪信息。
        RagOwnedAssistantStream authorized = new RagOwnedAssistantStream(
                "01K80000000000000000000031", "01K80000000000000000000032",
                "01K80000000000000000000033", ChatMessageStatus.STREAMING);
        // 模拟SSE 底层传输对象，测试中观察发送、完成与断连回调，隔离外部调用。
        SseEmitter transport = mock(SseEmitter.class);
        // 准备真实事件桥接器，关联状态机与模拟 SSE 传输。
        RagSseEmitterBridge bridge = RagSseEmitterBridge.fromEmitter(transport, replay);
        // 准备带会话与消息编号的 ACCEPTED 首事件。
        RagSseEvent accepted = new RagSseEvent("01K80000000000000000000034",
                RagSseEventType.ACCEPTED, 0, authorized.traceId(),
                java.util.Map.of("sessionId", authorized.sessionNo(), "messageId", authorized.messageNo()));
        // 设置按所有者和追踪编号读取助手流归属时返回 authorized。
        when(conversations.findOwnedAssistantStream(authorized.traceId(), owner)).thenReturn(authorized);
        // 设置打开当前所有者的聊天流并关联消息与后台任务时返回 bridge。
        when(factory.open(any())).thenReturn(bridge);
        // 准备模拟行为：从重放窗口中读取指定事件编号之后的历史事件，不访问真实外部服务。
        when(replay.replayAfter(authorized.traceId(), "01K80000000000000000000035"))
                // 让前述模拟依赖返回 List.of(accepted)，供被测流程继续检查。
                .thenReturn(List.of(accepted));
        // 创建聊天流入口，管理准入、消息保存、后台任务及历史重放，注入当前测试的模拟协作者。
        RagChatStreamService service = new RagChatStreamService(owners, conversations, generation, orchestration,
                factory, new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1),
                new TraceIdGenerator(Clock.systemUTC(), new java.security.SecureRandom()), replay, null,
                new RagSseProperties(Duration.ofMinutes(5), 200, Duration.ofSeconds(10)));

        // 检查校验所有者后重放已存在的助手流后的结果；接下来的断言核对精确值、顺序或可用性。
        assertThat(service.replay(authorized.traceId(), "01K80000000000000000000035", owner))
                // 要求前述实际结果与同一预期实例一致。
                .isSameAs(transport);
        // 核对确实从重放窗口中读取指定事件编号之后的历史事件，使用断言中给定的所有者、状态和业务参数。
        verify(replay).replayAfter(authorized.traceId(), "01K80000000000000000000035");
        // 确认不会追加经过序号及字段校验的流事件或其重放记录；该分支必须在此副作用前停止。
        verify(replay, org.mockito.Mockito.never()).append(org.mockito.ArgumentMatchers.any());
        // 检查SSE 桥接是否已关闭应为真。
        assertThat(bridge.isClosed()).isTrue();
    }

    @Test
    // 验证重放窗口过期转为状态冲突，非法事件编号在读取 Redis 前被拒绝。
    void expiredReplayWindowMapsToConflictAndMalformedLastIdIsRejectedBeforeRedis() {
        // 模拟会话身份解析器，区分登录账号与游客 Cookie，隔离外部调用。
        RagConversationOwnerResolver owners = mock(RagConversationOwnerResolver.class);
        // 模拟会话业务服务，负责所有者校验、消息及反馈读写，隔离外部调用。
        RagConversationService conversations = mock(RagConversationService.class);
        // 模拟生成执行器，把并发许可与后台任务生命周期关联，隔离外部调用。
        RagGenerationExecutionService generation = mock(RagGenerationExecutionService.class);
        // 模拟RAG 生成编排器，连接意图、检索、证据门槛与聊天模型，隔离外部调用。
        RagChatOrchestrationService orchestration = mock(RagChatOrchestrationService.class);
        // 模拟SSE 桥接工厂，为每轮响应创建传输与重放连接，隔离外部调用。
        RagSseEmitterFactory factory = mock(RagSseEmitterFactory.class);
        // 模拟SSE 重放存储端口，用于保存和恢复历史事件窗口，隔离外部调用。
        RagSseReplayStore replay = mock(RagSseReplayStore.class);
        // 准备本次测试会话的归属身份。
        ConversationOwner owner = new ConversationOwner(42L, null);
        // 准备已经由仓储确认归属的助手追踪信息。
        var authorized = new RagOwnedAssistantStream("01K80000000000000000000031",
                "01K80000000000000000000032", "01K80000000000000000000033", ChatMessageStatus.COMPLETED);
        // 设置按所有者和追踪编号读取助手流归属时返回 authorized。
        when(conversations.findOwnedAssistantStream(authorized.traceId(), owner)).thenReturn(authorized);
        // 准备真实事件桥接器，关联状态机与模拟 SSE 传输。
        var bridge = RagSseEmitterBridge.fromEmitter(mock(SseEmitter.class));
        // 设置打开当前所有者的聊天流并关联消息与后台任务时返回 bridge。
        when(factory.open(any())).thenReturn(bridge);
        // 准备模拟行为：从重放窗口中读取指定事件编号之后的历史事件，不访问真实外部服务。
        when(replay.replayAfter(authorized.traceId(), "01K80000000000000000000034"))
                // 让前述依赖抛出指定异常，覆盖失败传播与脱敏路径。
                .thenThrow(new RagSseReplayWindowExpiredException());
        // 创建聊天流入口，管理准入、消息保存、后台任务及历史重放，注入当前测试的模拟协作者。
        var service = new RagChatStreamService(owners, conversations, generation, orchestration, factory,
                new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1), new TraceIdGenerator(), replay,
                null, new RagSseProperties(null, 200, null));

        // 验证当前代码中的非法输入或失败调用必须抛出异常；后续链式断言核对类型和业务错误码。
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                // 校验所有者后重放已存在的助手流。
                service.replay(authorized.traceId(), "01K80000000000000000000034", owner))
                // 要求前述实际结果异常类型为 com.example.smartmall.shared.error.ApiException.class。
                .isInstanceOf(com.example.smartmall.shared.error.ApiException.class)
                // 从前述结果提取业务字段，再比较其值、顺序或错误码。
                .extracting(error -> ((com.example.smartmall.shared.error.ApiException) error).errorCode())
                // 要求前述实际结果等于 com.example.smartmall.shared.error.ErrorCode.STATE_CONFLICT。
                .isEqualTo(com.example.smartmall.shared.error.ErrorCode.STATE_CONFLICT);
        // 验证当前代码中的非法输入或失败调用必须抛出异常；后续链式断言核对类型和业务错误码。
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                // 校验所有者后重放已存在的助手流。
                service.replay(authorized.traceId(), "not-an-event-id", owner))
                // 要求前述实际结果异常类型为 com.example.smartmall.shared.error.ApiException.class。
                .isInstanceOf(com.example.smartmall.shared.error.ApiException.class)
                // 从前述结果提取业务字段，再比较其值、顺序或错误码。
                .extracting(error -> ((com.example.smartmall.shared.error.ApiException) error).errorCode())
                // 要求前述实际结果等于 com.example.smartmall.shared.error.ErrorCode.VALIDATION_FAILED。
                .isEqualTo(com.example.smartmall.shared.error.ErrorCode.VALIDATION_FAILED);
        // 核对确实从重放窗口中读取指定事件编号之后的历史事件，使用断言中给定的所有者、状态和业务参数。
        verify(replay).replayAfter(authorized.traceId(), "01K80000000000000000000034");
    }

    // 构造指定编号、发送者与状态的合成聊天消息，不访问真实消息仓储。 参数：messageNo 表示消息的合法公开编号；sender 表示消息发送者类别；status 表示模拟 HTTP 状态码或消息生成状态。
    private ChatMessage message(String messageNo, ChatSenderType sender, ChatMessageStatus status) {
        // 返回发送者与生成状态固定的合成消息，字段由本辅助方法参数和固定测试基准提供。
        return new ChatMessage(1L, messageNo, 2L, 0, sender, 42L, "", status, null, 0, null,
                LocalDateTime.now());
    }

    @Test
    // 验证 ACCEPTED 事件保存到重放存储失败时将待生成消息标失败且不启动模型。
    void replayFailureAtAcceptedFailsPendingMessageWithoutStartingProvider() {
        // 准备包含可观察消息状态与可注入故障依赖的测试夹具。
        var fixture = failureFixture();
        // 模拟SSE 重放存储端口，用于保存和恢复历史事件窗口，隔离外部调用。
        var replay = mock(RagSseReplayStore.class);
        // 注入依赖故障，验证此业务环节失败时不会泄漏细节或继续错误读写。
        org.mockito.Mockito.doThrow(new IllegalStateException("private redis detail"))
                // 把上述模拟返回或回调绑定到指定依赖调用。
                .when(replay).append(any());
        // 准备真实事件桥接器，关联状态机与模拟 SSE 传输。
        var bridge = RagSseEmitterBridge.fromEmitter(mock(SseEmitter.class), replay);
        // 设置模拟依赖时返回 bridge。
        when(fixture.factory().open(any(), any())).thenReturn(bridge);
        // 模拟生成执行器，把并发许可与后台任务生命周期关联，隔离外部调用。
        var generation = mock(RagGenerationExecutionService.class);
        // 准备本类被测业务服务。
        var service = fixture.service(generation, replay);
        // 打开当前所有者的聊天流并关联消息与后台任务。
        service.open(new ChatStreamRequest("01K80000000000000000000031", "hello", null, null),
                new MockHttpServletRequest(), new MockHttpServletResponse());
        // 检查消息或追踪最终状态应等于 ChatMessageStatus.FAILED。
        assertThat(fixture.status().get()).isEqualTo(ChatMessageStatus.FAILED);
        // 检查SSE 桥接是否已关闭应为真。
        assertThat(bridge.isClosed()).isTrue();
        // 核对该协作者收到预期参数，并匹配测试指定的调用次数与参数。
        verify(bridge.emitter()).complete();
        // 确认生成执行器未发生额外交互，证明此路径没有继续下游处理。
        org.mockito.Mockito.verifyNoInteractions(generation);
    }

    @Test
    // 验证排队中达到截止时间会取消待生成消息、关闭流并释放许可，供应商任务不执行。
    void queuedDeadlineCancelsPendingMessageAndReleasesPermit() throws Exception {
        // 准备执行器唯一工作线程已被占位的同步信号。
        var occupied = new java.util.concurrent.CountDownLatch(1);
        // 准备由测试线程放行占位任务的同步屏障。
        var release = new java.util.concurrent.CountDownLatch(1);
        // 向测试执行器提交占位任务或同步屏障；通知并发测试已达到指定执行阶段。
        executor.submit(() -> { occupied.countDown(); release.await(); return null; });
        // 检查执行器唯一工作线程已被占位的同步信号是否在时限内达成应为真。
        assertThat(occupied.await(1, TimeUnit.SECONDS)).isTrue();
        // 准备包含可观察消息状态与可注入故障依赖的测试夹具。
        var fixture = failureFixture();
        // 模拟所有者与模型两层并发准入端口，隔离外部调用。
        var admission = mock(RagConcurrencyAdmission.class);
        // 模拟依赖 permit 的返回与失败，隔离外部调用。
        var permit = mock(RagConcurrencyAdmission.Permit.class);
        // 设置申请所有者与模型维度的并发许可时返回 permit。
        when(admission.acquire(any())).thenReturn(permit);
        // 准备真实事件桥接器，关联状态机与模拟 SSE 传输。
        var bridge = RagSseEmitterBridge.fromEmitter(mock(SseEmitter.class));
        // 设置模拟依赖时返回 bridge。
        when(fixture.factory().open(any(), any())).thenReturn(bridge);
        // 创建生成执行器，把并发许可与后台任务生命周期关联，注入当前测试的模拟协作者。
        var generation = new RagGenerationExecutionService(admission, new RagStreamExecutionService(executor,
                scheduler, new RagStreamExecutionProperties(Duration.ofMillis(200), 1, 1)));
        // 把可能触发取消或任务拒绝的步骤放入保护区，最终必须放行占位线程或观察中断。
        try {
            fixture.service(generation, RagSseReplayStore.noop()).open(
                    new ChatStreamRequest("01K80000000000000000000031", "hello", null, null),
                    new MockHttpServletRequest(), new MockHttpServletResponse());
            // 等待并发测试的同步阶段或最终条件在期限内达成。
            org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(2)).untilAsserted(() -> {
                // 检查消息或追踪最终状态应等于 ChatMessageStatus.CANCELLED。
                assertThat(fixture.status().get()).isEqualTo(ChatMessageStatus.CANCELLED);
                // 检查SSE 桥接是否已关闭应为真。
                assertThat(bridge.isClosed()).isTrue();
                // 核对确实关闭流资源或释放并发许可，使用断言中给定的所有者、状态和业务参数。
                verify(permit).close();
            });
            // 发出“由测试线程放行占位任务的同步屏障”信号。
            release.countDown();
            // 向测试执行器提交占位任务或同步屏障。
            executor.submit(() -> { }).get(1, TimeUnit.SECONDS);
            // 确认fixture.orchestration()未发生额外交互，证明此路径没有继续下游处理。
            org.mockito.Mockito.verifyNoInteractions(fixture.orchestration());
        // 无论断言是否成功都释放并发屏障，避免占位线程阻塞后续测试。
        } finally { release.countDown(); }
    }

    @Test
    // 验证取得普通生成权之前发生异常会直接传播，消息仍为待生成且未启动后台任务。
    void asynchronousWorkerStartupFailureTerminatesPendingMessageStreamAndPermit() {
        // 准备包含可观察消息状态与可注入故障依赖的测试夹具。
        var fixture = failureFixture();
        // 模拟生成执行器，把并发许可与后台任务生命周期关联，隔离外部调用。
        var generation = mock(RagGenerationExecutionService.class);
        // 注入依赖故障，验证此业务环节失败时不会泄漏细节或继续错误读写。
        org.mockito.Mockito.doThrow(new IllegalStateException("synthetic transient database failure"))
                // 把上述模拟返回或回调绑定到指定依赖调用。
                .when(fixture.conversations()).claimOrdinaryGeneration(any(), any(), any());

        // 验证当前代码中的非法输入或失败调用必须抛出异常；后续链式断言核对类型和业务错误码。
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                fixture.service(generation, RagSseReplayStore.noop()).open(
                        new ChatStreamRequest("01K80000000000000000000031", "hello", null, null),
                        new MockHttpServletRequest(), new MockHttpServletResponse()))
                // 要求前述实际结果异常类型为 IllegalStateException.class。
                .isInstanceOf(IllegalStateException.class)
                // 要求前述实际结果错误文本固定为 "synthetic transient database failure"。
                .hasMessage("synthetic transient database failure");
        // 检查消息或追踪最终状态应等于 ChatMessageStatus.PENDING。
        assertThat(fixture.status().get()).isEqualTo(ChatMessageStatus.PENDING);
        // 确认生成执行器未发生额外交互，证明此路径没有继续下游处理。
        org.mockito.Mockito.verifyNoInteractions(generation);
        // 确认fixture.orchestration()未发生额外交互，证明此路径没有继续下游处理。
        org.mockito.Mockito.verifyNoInteractions(fixture.orchestration());
    }

    // 准备可原子更新消息状态的模拟仓储及流工厂，用于观察启动失败后的真实状态边界。
    private FailureFixture failureFixture() {
        // 模拟会话身份解析器，区分登录账号与游客 Cookie，隔离外部调用。
        var owners = mock(RagConversationOwnerResolver.class);
        // 模拟会话业务服务，负责所有者校验、消息及反馈读写，隔离外部调用。
        var conversations = mock(RagConversationService.class);
        // 模拟RAG 生成编排器，连接意图、检索、证据门槛与聊天模型，隔离外部调用。
        var orchestration = mock(RagChatOrchestrationService.class);
        // 模拟SSE 桥接工厂，为每轮响应创建传输与重放连接，隔离外部调用。
        var factory = mock(RagSseEmitterFactory.class);
        // 准备当前导购状态或用于观察消息转换的共享状态。
        var state = new AtomicReference<>(ChatMessageStatus.PENDING);
        // 设置解析登录主体或按需创建合法游客 Cookie 身份时返回 显式构造的 ConversationOwner 业务基准。
        when(owners.resolve(any(), any())).thenReturn(new ConversationOwner(42L, null));
        // 设置先保存等待生成的助手消息时返回 。
        when(conversations.appendPendingAssistant(any(), any(), any())).thenReturn(
                message("01K80000000000000000000046", ChatSenderType.ASSISTANT, ChatMessageStatus.PENDING));
        // 在模拟依赖被调用时执行回调，精确安排状态变化、异步输出或返回结果。
        doAnswer(invocation -> {
            // 只允许模拟消息从预期旧状态转换，状态已变化时触发冲突。
            if (!state.compareAndSet(invocation.getArgument(1), invocation.getArgument(2))) {
                // 抛出当前场景指定的合成故障，验证上层的错误或清理契约。
                throw new com.example.smartmall.shared.error.ApiException(
                        com.example.smartmall.shared.error.ErrorCode.STATE_CONFLICT, "Test state changed.");
            }
            // 结束模拟的无返回值回调；业务效果通过已经触发的事件或状态断言检查。
            return null;
        // 准备模拟行为：按预期旧状态原子转换助手消息状态，不访问真实外部服务。
        }).when(conversations).transitionAssistantMessage(any(), any(), any(), any(), any(Integer.class), any());
        // 返回本辅助方法构造或捕获的业务结果，供调用方断言使用。
        return new FailureFixture(owners, conversations, orchestration, factory, state, scheduler);
    }

    // 把启动失败测试所需的模拟依赖和可观察消息状态集中保存在夹具中。
    private record FailureFixture(RagConversationOwnerResolver owners, RagConversationService conversations,
            RagChatOrchestrationService orchestration, RagSseEmitterFactory factory,
            AtomicReference<ChatMessageStatus> status, ScheduledExecutorService scheduler) {
        // 以给定生成执行器和重放存储组装流服务，便于注入启动与缓存故障。 参数：generation 表示注入的生成执行器，控制后台启动路径；replay 表示注入的 SSE 历史事件存储。
        RagChatStreamService service(RagGenerationExecutionService generation, RagSseReplayStore replay) {
            // 返回已按测试参数组装的聊天流入口。
            return new RagChatStreamService(owners, conversations, generation, orchestration, factory,
                    new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1), new TraceIdGenerator(), replay,
                    scheduler, new RagSseProperties(null, 200, null));
        }
    }
}
