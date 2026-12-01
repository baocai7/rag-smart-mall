// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import com.example.smartmall.rag.api.ChatStreamRequest;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.ChatClient;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.ChatProviderQuotaExhaustedException;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.ChatMessage;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.ChatMessageStatus;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.CitationSnapshot;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.EvidencePolicy;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagSseEvent;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagSseEventType;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagPromptVersion;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagRetrievalCandidate;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RetrievalHitSnapshot;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.TraceSnapshot;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.List;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.Map;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.LinkedHashMap;
// 引入后台执行与调度能力，限制任务期限并处理线程取消。
import java.util.concurrent.CancellationException;
// 引入原子变量，协调流任务、取消和清理之间的跨线程竞争。
import java.util.concurrent.atomic.AtomicLong;
// 使用回调传递流事件，不绑定具体传输实现。
import java.util.function.Consumer;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;

/** Executes the provider-neutral RAG-only path after HTTP admission. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 处理已准入的 RAG 生成链路，串联意图、证据、提示词、模型流和最终持久化。
public class RagChatOrchestrationService {

    // 限制模型单次生成的最大 token 数。
    private static final int MAX_OUTPUT_TOKENS = 1_024;
    // 使用较低温度减少知识回答随机性。
    private static final double TEMPERATURE = 0.2d;

    // 保存意图路由器。
    private final RagIntentRouter router;
    // 保存知识检索端口。
    private final RagKnowledgeRetrievalPort retrieval;
    // 保存按分区组装并校验提示词的服务。
    private final RagPromptAssembler prompts;
    // 保存模型聊天客户端。
    private final ChatClient chat;
    // 保存会话及消息持久化边界。
    private final RagConversationService conversations;
    // 保存购物 RAG 模板版本提供器。
    private final RagPromptVersionProvider promptVersions;
    // 保存回答与证据原子提交服务。
    private final RagAnswerCompletionService completion;
    // 保存导购编排服务。
    private final GuideConversationOrchestrationService guide;

    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public RagChatOrchestrationService(RagIntentRouter router,
            RagKnowledgeRetrievalPort retrieval, RagPromptAssembler prompts, ChatClient chat,
            RagConversationService conversations, RagPromptVersionProvider promptVersions,
            RagAnswerCompletionService completion,GuideConversationOrchestrationService guide) {
        // 装配意图路由器。
        this.router = router;
        // 装配知识检索端口。
        this.retrieval = retrieval;
        // 装配按分区组装并校验提示词的服务。
        this.prompts = prompts;
        // 装配模型聊天客户端。
        this.chat = chat;
        // 装配会话及消息持久化边界。
        this.conversations = conversations;
        // 装配购物 RAG 模板版本提供器。
        this.promptVersions = java.util.Objects.requireNonNull(promptVersions, "promptVersions");
        // 装配回答与证据原子提交服务。
        this.completion = java.util.Objects.requireNonNull(completion, "completion");
        // 装配导购编排服务。
        this.guide = java.util.Objects.requireNonNull(guide,"guide");
    }

    // 执行已准入的生成工作，并按检索、生成、引用、完成的协议顺序发送事件。
    public void run(ChatStreamRequest request, ConversationOwner owner, String traceId,
            ChatMessage assistant, RagStreamExecutionService.CancellationToken token,
            Consumer<RagSseEvent> sink, RagSseEmitterBridge bridge, EventFactory events) {
        // 不需要导购栅栏的调用使用空检查函数，复用统一生成流程。
        run(request,owner,traceId,assistant,token,sink,bridge,events,()->{});
    }
    // 执行已准入的生成工作，并按检索、生成、引用、完成的协议顺序发送事件。
    public void run(ChatStreamRequest request, ConversationOwner owner, String traceId,
            ChatMessage assistant, RagStreamExecutionService.CancellationToken token,
            Consumer<RagSseEvent> sink, RagSseEmitterBridge bridge, EventFactory events,Runnable checkGeneration) {
        // 构造本次工作线程的单调计时器，固定当前处理阶段所需的字段。
        RagStreamTiming timing = new RagStreamTiming();
        // 初始化从一开始递增的协议事件序号，由参与工作与清理的线程原子更新。
        AtomicLong sequence = new AtomicLong(1);
        try {
            // 用当前消息、显式商品范围与认证状态计算业务路由。
            var route = router.route(request.message(), request.productId(), !owner.isGuest());
            // 显式携带导购轮次且问题属于导购范围时转交导购编排。
            if(request.guideTurn()!=null && router.plansGuide(request.message(),route)) {
                // 导购处理完成即返回，避免再执行一遍知识 RAG。
                guide.run(request,owner,traceId,assistant,token,sink,bridge,events,checkGeneration);return;
            }
            // 当前路由需要认证但未满足时不调用检索和模型。
            if (!route.allowed()) {
                // 将认证拒绝保存为已完成的解释消息，并发送不可重试错误。
                fail(assistant, ChatMessageStatus.COMPLETED, "Login is required for this assistant request.",
                        "RAG_AUTHENTICATION_REQUIRED", traceId, sequence.getAndIncrement(), sink, bridge, events, false);
                // 该分支已完成本轮处理，立即返回以免继续执行后续路径。
                return;
            }
            // 推送当前处理阶段，让前端显示检索、生成或降级状态；向调用方提供的事件出口传递本次协议事件。
            sink.accept(events.create(traceId, RagSseEventType.STATUS, sequence.getAndIncrement(),
                    Map.of("stage", "RETRIEVING")));
            // 检查调用是否已被取消，避免取消后继续检索、生成或推送。
            token.throwIfCancelled();

            // 执行知识检索，并由返回的证据决策决定是否允许使用。
            RagKnowledgeRetrievalPort.RetrievalResult result = retrieval.retrieve(request.message(),
                    request.productId());
            // 发送检索完成事实，包括候选数量与耗时；向调用方提供的事件出口传递本次协议事件。
            sink.accept(events.create(traceId, RagSseEventType.RETRIEVAL, sequence.getAndIncrement(),
                    Map.of("count", result.candidateCount(), "durationMs", result.durationMs())));
            // 检查调用是否已被取消，避免取消后继续检索、生成或推送。
            token.throwIfCancelled();

            // 读取是否允许注入证据的策略决策，作为本轮后续校验和返回的依据。
            RagKnowledgeRetrievalPort.Decision decision = result.decision();
            // 证据门禁不允许回答时直接澄清或拒绝，不访问聊天模型。
            if (decision.type() != RagKnowledgeRetrievalPort.DecisionType.ALLOW) {
                // 推送当前处理阶段，让前端显示检索、生成或降级状态；向调用方提供的事件出口传递本次协议事件。
                sink.accept(events.create(traceId, RagSseEventType.STATUS, sequence.getAndIncrement(),
                        Map.of("stage", "DEGRADED")));
                // 区分找到部分相关证据与完全缺少可靠证据，使用固定说明文本。
                String refusal = decision.type() == RagKnowledgeRetrievalPort.DecisionType.CLARIFY
                        ? "我找到了相关内容，但证据还不足以给出确定答案。请补充商品或问题范围。"
                        : "当前没有足够可靠的知识证据回答这个问题。";
                // 按预期状态迁移助手消息，避免并发终态相互覆盖。
                conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.STREAMING,
                        ChatMessageStatus.COMPLETED, refusal, 0,
                        "{\"code\":\"RAG_NO_EVIDENCE\"}");
                // 发送明确错误码、说明和是否允许重试的失败事件；向调用方提供的事件出口传递本次协议事件。
                sink.accept(events.create(traceId, RagSseEventType.ERROR, sequence.getAndIncrement(), Map.of(
                        "code", "RAG_NO_EVIDENCE", "message", refusal, "retryable", false,
                        "traceId", traceId)));
                // 该分支已完成本轮处理，立即返回以免继续执行后续路径。
                return;
            }

            // 推送当前处理阶段，让前端显示检索、生成或降级状态；向调用方提供的事件出口传递本次协议事件。
            sink.accept(events.create(traceId, RagSseEventType.STATUS, sequence.getAndIncrement(),
                    Map.of("stage", "GENERATING")));
            // 按既有顺序转换证据门禁选中的提示词候选，保留本轮输入中已校验的事实。
            var promptEvidence = decision.selected().stream().map(this::toPromptCandidate).toList();
            // 读取当前已启用的购物 RAG 模板版本，不使用静默兜底。
            RagPromptVersion promptVersion = promptVersions.activeShoppingRag();
            // 读取本轮使用的模板或组装提示词，作为本轮后续校验和返回的依据。
            var prompt = prompts.assemble(request.message(), promptEvidence, List.of(), request.constraints(),
                    promptVersion);
            // 构造将写入消息并发送给前端的答案，固定当前处理阶段所需的字段。
            StringBuilder answer = new StringBuilder();
            // 记录模型生成阶段的单调时钟起点。
            timing.startGeneration();
            // 在产生模型调用或提交结果前复核生成权与当前导购状态。
            checkGeneration.run();
            // 调用模型流并逐段处理增量文本，所有输出仍受取消检查约束。
            chat.stream(new ChatClient.ChatRequest(
                    List.of(new ChatClient.Message("user", prompt.text())), MAX_OUTPUT_TOKENS, TEMPERATURE), delta -> {
                        // 检查调用是否已被取消，避免取消后继续检索、生成或推送。
                        token.throwIfCancelled();
                        // 只发送非空模型增量，空段不影响首 token 统计。
                        if (!delta.text().isEmpty()) {
                            // 只在首个非空增量到达时记录首字耗时。
                            timing.recordFirstToken();
                            // 把本次模型增量追加到最终将提交的完整答案中。
                            answer.append(delta.text());
                            // 为这段非空模型增量分配下一事件序号。
                            long eventSequence = sequence.getAndIncrement();
                            // 发送有序文本增量，前端据此追加本次回答；向调用方提供的事件出口传递本次协议事件。
                            sink.accept(events.create(traceId, RagSseEventType.TOKEN,
                                    eventSequence, Map.of("sequence", eventSequence, "text", delta.text())));
                        }
                    });
            // 记录生成阶段结束时间，供本轮追踪与完成事件统计。
            timing.finishGeneration();
            // 检查调用是否已被取消，避免取消后继续检索、生成或推送。
            token.throwIfCancelled();
            // 模型没有返回可见正文时按依赖异常处理，不提交空成功答案。
            if (answer.isEmpty()) {
                // 报告系统依赖或内部事实不完整，阻止输出伪成功结果。
                throw new IllegalStateException("Chat provider returned an empty completion.");
            }
            // 读取连续编号的引用快照集合，作为本轮后续校验和返回的依据。
            List<CitationSnapshot> citations = citations(decision.selected());
            // 先事务提交完整答案与引用，提交成功后再发送引用和完成事件。
            completeAnswer(request, owner, traceId, assistant, route, result, decision, promptVersion, citations,
                    answer.toString(), timing, token::throwIfCancelled,checkGeneration);
            // 按最终引用序号向前端发送已保存的来源快照。
            for (CitationSnapshot citation : citations) {
                // 建立当前引用事件载荷，后续填入序号及可追溯来源信息。
                Map<String, Object> citationData = new LinkedHashMap<>();
                // 填写引用的公开来源与定位字段，数值身份按字符串传输。
                citationData.put("index", citation.ordinal());
                // 填写引用的公开来源与定位字段，数值身份按字符串传输。
                citationData.put("sourceId", Long.toUnsignedString(citation.sourceId()));
                // 填写引用的公开来源与定位字段，数值身份按字符串传输。
                citationData.put("sourceTitle", citation.sourceTitleSnapshot());
                // 填写引用的公开来源与定位字段，数值身份按字符串传输。
                citationData.put("quote", citation.quoteSnapshot());
                // 只有存在知识版本 ID 时才发送版本定位。
                if (citation.knowledgeVersionId() != null) {
                    // 填写引用的公开来源与定位字段，数值身份按字符串传输。
                    citationData.put("versionId", Long.toUnsignedString(citation.knowledgeVersionId()));
                }
                // 只有存在来源版本快照时才发送其版本号。
                if (citation.sourceVersionSnapshot() != null) {
                    // 填写引用的公开来源与定位字段，数值身份按字符串传输。
                    citationData.put("sourceVersion", citation.sourceVersionSnapshot());
                }
                // 只有存在数据库分块 ID 时才发送分块定位。
                if (citation.chunkId() != null) {
                    // 填写引用的公开来源与定位字段，数值身份按字符串传输。
                    citationData.put("chunkId", Long.toUnsignedString(citation.chunkId()));
                }
                // 有页码定位时补充页码。
                if (citation.pageNo() != null) {
                    // 填写引用的公开来源与定位字段，数值身份按字符串传输。
                    citationData.put("pageNo", citation.pageNo());
                }
                // 证据关联具体商品时补充商品身份。
                if (citation.productId() != null) {
                    // 填写引用的公开来源与定位字段，数值身份按字符串传输。
                    citationData.put("productId", Long.toUnsignedString(citation.productId()));
                }
                // 发送已提交的来源与引用定位，供前端展示证据；向调用方提供的事件出口传递本次协议事件。
                sink.accept(events.create(traceId, RagSseEventType.CITATION, sequence.getAndIncrement(), citationData));
            }
            // 发送完成终态及消息身份，本轮传输随后关闭；向调用方提供的事件出口传递本次协议事件。
            sink.accept(events.create(traceId, RagSseEventType.DONE, sequence.getAndIncrement(), Map.of(
                    "status", "COMPLETED", "messageId", assistant.messageNo(), "durationMs", timing.totalMs(),
                    "traceId", traceId)));
        // 保留取消语义向上传播，让调用方执行统一清理。
        } catch (CancellationException exception) {
            try {
                // 按预期状态迁移助手消息，避免并发终态相互覆盖。
                conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.STREAMING,
                        ChatMessageStatus.CANCELLED, "", 0, null);
            // 容忍其他线程已抢先完成终态或清理，避免覆盖原始结果。
            } catch (RuntimeException ignored) {
                // The transport may have won the terminal race.
            }
            // 保留原始业务或取消异常，交给上层统一响应与资源清理。
            throw exception;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (RuntimeException exception) {
            // 识别应用侧每日模型调用额度耗尽。
            boolean dailyLimited = exception instanceof com.example.smartmall.shared.error.RateLimitException;
            // 识别聊天供应商账户配额耗尽。
            boolean chatQuota = exception instanceof ChatProviderQuotaExhaustedException;
            // 识别向量供应商账户配额耗尽。
            boolean embeddingQuota = exception instanceof EmbeddingQuotaExhaustedException;
            // 按实际异常区分应用日配额、聊天配额、向量配额和一般依赖不可用。
            String code = dailyLimited ? "MODEL_DAILY_CALL_LIMIT"
                    : chatQuota ? "CHAT_PROVIDER_QUOTA_EXHAUSTED"
                    : embeddingQuota ? "EMBEDDING_PROVIDER_QUOTA_EXHAUSTED" : "RAG_DEPENDENCY_UNAVAILABLE";
            // 持久化失败原因并决定是否允许重试；额度耗尽不标为可重试。
            fail(assistant, ChatMessageStatus.FAILED, dailyLimited
                            ? "Today's model call limit has been reached. Please use ordinary search."
                            : "Assistant dependencies are temporarily unavailable.",
                    code, traceId, sequence.getAndIncrement(), sink, bridge, events,
                    !dailyLimited && !chatQuota && !embeddingQuota);
        }
    }

    // 只把证据策略允许的字段送入提示词，保留来源、页码和可信度。
    private EvidencePolicy.Candidate toPromptCandidate(RagKnowledgeRetrievalPort.Candidate candidate) {
        // 将检索候选投影为提示词证据，仅保留来源身份、原文、页码与分数。
        return new EvidencePolicy.Candidate(candidate.sourceId(), candidate.versionId(), candidate.chunkId(),
                candidate.pageFrom(), candidate.pageTo(), candidate.contentHash(), candidate.quote(),
                candidate.score(), candidate.activeAndVerified());
    }

    // 把选中证据转换为命中与引用快照，构建追踪并选择普通或带栅栏的完成事务。
    private void completeAnswer(ChatStreamRequest request, ConversationOwner owner, String traceId,
            ChatMessage assistant, com.example.smartmall.rag.domain.RagRouteDecision route,
            RagKnowledgeRetrievalPort.RetrievalResult result,
            RagKnowledgeRetrievalPort.Decision decision, RagPromptVersion promptVersion,
            List<CitationSnapshot> citations, String answer, RagStreamTiming timing, Runnable checkCancelled,Runnable checkGeneration) {
        // 建立用于收集本轮检索候选快照的列表，按后续处理顺序逐项加入。
        List<RagRetrievalCandidate> candidates = new java.util.ArrayList<>();
        // 读取从一开始的命中排名，作为本轮后续校验和返回的依据。
        int rank = 1;
        // 按选中顺序建立命中快照，排名从一递增。
        for (RagKnowledgeRetrievalPort.Candidate candidate : decision.selected()) {
            // 记录检索渠道、排名、知识身份、分数和内容哈希。
            RetrievalHitSnapshot hit = new RetrievalHitSnapshot("RRF", rank++, parseId(candidate.chunkId()),
                    parseId(candidate.sourceId()), parseId(candidate.versionId()), parseId(candidate.productId()),
                    candidate.score(), true, candidate.pageFrom(), candidate.contentHash(),
                    "{\"channel\":\"hybrid\"}");
            // 把命中定位与实际正文、来源标题及版本保存在同一候选快照。
            candidates.add(new RagRetrievalCandidate(hit,
                    candidate.content() == null ? candidate.quote() : candidate.content(), candidate.sourceTitle(),
                    candidate.sourceVersion()));
        }
        // 构造与当前消息、归属、模板和阶段耗时关联的追踪快照。
        var trace=new TraceSnapshot(traceId, request.message(), assistant.sessionId(),
                owner.userId(), null, assistant.id(), route.intent().name(), "COMPLETED", null, null,
                promptVersion.id(), "knowledge_active", decision.selected().size(), decision.selected().size(), 0,
                boundedMillis(result.durationMs()), 0, timing.firstTokenMs(), timing.generationMs(), timing.totalMs(), 0, 0,
                null, null, null);
        // 在发送最终引用与完成事件前，事务提交答案和关联证据。
        if (request.guideTurn()==null) completion.complete(assistant,owner,answer,trace,candidates,citations,checkCancelled);
        // 在发送最终引用与完成事件前，事务提交答案和关联证据。
        else completion.completeFenced(assistant,owner,answer,trace,candidates,citations,checkCancelled,checkGeneration);
    }

    // 要求来源、知识版本、分块与摘录完整，为选中证据分配连续引用序号。
    private List<CitationSnapshot> citations(List<RagKnowledgeRetrievalPort.Candidate> selected) {
        // 建立用于收集当前操作返回的结果的列表，按后续处理顺序逐项加入。
        List<CitationSnapshot> result = new java.util.ArrayList<>();
        // 读取从一开始的引用序号，作为本轮后续校验和返回的依据。
        int ordinal = 1;
        // 逐条选中证据生成连续引用编号，并校验可追溯的来源字段。
        for (RagKnowledgeRetrievalPort.Candidate candidate : selected) {
            // 读取知识来源的数据库 ID，作为本轮后续校验和返回的依据。
            Long sourceId = parseId(candidate.sourceId());
            // 读取知识版本的数据库 ID，作为本轮后续校验和返回的依据。
            Long versionId = parseId(candidate.versionId());
            // 读取知识分块的数据库 ID，作为本轮后续校验和返回的依据。
            Long chunkId = parseId(candidate.chunkId());
            // 读取关联商品的数据库 ID，作为本轮后续校验和返回的依据。
            Long productId = parseId(candidate.productId());
            // 缺少来源、版本、分块、标题、版本号或非空摘录时拒绝提交引用。
            if (sourceId == null || versionId == null || chunkId == null || candidate.sourceTitle() == null
                    || candidate.sourceTitle().isBlank() || candidate.sourceVersion() == null
                    || candidate.quote() == null || candidate.quote().isBlank()) {
                // 报告系统依赖或内部事实不完整，阻止输出伪成功结果。
                throw new IllegalStateException("Selected knowledge evidence is missing citation metadata.");
            }
            // 固定本次引用的来源身份、版本、序号、页码和原文。
            result.add(new CitationSnapshot(sourceId, versionId, chunkId, productId, ordinal++, candidate.pageFrom(),
                    candidate.sourceTitle(), candidate.sourceVersion(), candidate.quote()));
        }
        // 复制为不可变列表，防止返回后被外部修改已校验的快照。
        return List.copyOf(result);
    }

    // 解析可空的正整数定位 ID，越界或格式错误时返回空值。
    private Long parseId(String value) {
        try {
            // 按无符号 long 解析输入，随后仍要求结果在支持的正数范围内。
            long parsed = Long.parseUnsignedLong(value == null ? "" : value);
            // 正数 ID 才可作为引用定位，零值或有符号溢出结果视为不存在。
            return parsed > 0 ? parsed : null;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (NumberFormatException exception) {
            // 返回空值表达该可选字段不存在或该识别路径未命中。
            return null;
        }
    }

    // 在正整数范围内转换知识版本号，超出 int 范围时返回空值。
    private Integer parseVersion(String value) {
        // 读取已解析的输入或明确编辑指令，作为本轮后续校验和返回的依据。
        Long parsed = parseId(value);
        // 知识版本无法解析或超过 int 上限时保持空值，否则转换为整数版本。
        return parsed == null || parsed > Integer.MAX_VALUE ? null : parsed.intValue();
    }

    // 把耗时钳制到非负 int 范围，避免统计字段溢出。
    private int boundedMillis(long value) {
        // 耗时限制为非负 int 范围，防止长整型统计值溢出。
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0, value));
    }

    // 持久化失败或拒绝结果，并在传输仍打开时发送对应错误事件。
    private void fail(ChatMessage assistant, ChatMessageStatus status, String content, String code,
            String traceId, long sequence, Consumer<RagSseEvent> sink, RagSseEmitterBridge bridge,
            EventFactory events, boolean retryable) {
        // 按预期状态迁移助手消息，避免并发终态相互覆盖。
        conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.STREAMING,
                status, content, 0, "{\"code\":\"" + code + "\"}");
        // 仅在连接仍打开时发失败事件，否则直接完成传输。
        if (!bridge.isClosed()) {
            // 发送明确错误码、说明和是否允许重试的失败事件；向调用方提供的事件出口传递本次协议事件。
            sink.accept(events.create(traceId, RagSseEventType.ERROR, sequence, Map.of(
                    "code", code, "message", content, "retryable", retryable, "traceId", traceId)));
        } else {
            // 终态事件发送完成后幂等关闭底层传输。
            bridge.complete();
        }
    }

    // 约束为单一抽象方法，允许通过 lambda 注入实现。
    @FunctionalInterface
    // 将事件身份生成从业务编排中抽象出来。
    public interface EventFactory {
        // 构建有类型、同流序号、追踪号和 JSON 兼容载荷的协议事件。
        RagSseEvent create(String traceId, RagSseEventType type, long sequence, Map<String, Object> data);
    }
}
