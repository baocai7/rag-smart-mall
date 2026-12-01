package com.example.smartmall.rag.domain;

// 引入 ApiException，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 ArrayList，提供时间、集合、数值或传输等基础类型。
import java.util.ArrayList;
// 引入 HashSet，提供时间、集合、数值或传输等基础类型。
import java.util.HashSet;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;
// 引入 Locale，提供时间、集合、数值或传输等基础类型。
import java.util.Locale;
// 引入 Set，提供时间、集合、数值或传输等基础类型。
import java.util.Set;
// 引入 Pattern，提供时间、集合、数值或传输等基础类型。
import java.util.regex.Pattern;

/** In-memory contract state for one stream; transport and replay storage are separate concerns. */
// 一次 SSE 流的内存协议状态机；校验首事件、递增序号、工具配对、生成顺序与敏感字段。
public final class RagSseStream {

    // 追踪号必须符合 26 字符 ULID 格式。
    private static final Pattern ULID = Pattern.compile("[0-9A-HJKMNP-TV-Z]{26}");
    // 每个事件标识同样要求合法 ULID。
    private static final Pattern EVENT_ID = Pattern.compile("[0-9A-HJKMNP-TV-Z]{26}");
    // 明确禁止认证令牌、密钥、密码及原始提示词等敏感字段流出。
    private static final Set<String> SECRET_KEYS = Set.of(
            "access_token", "refresh_token", "authorization", "apikey", "api_key", "secret",
            "private_key", "prompt", "password", "credential", "credentials");
    // 阶段事件只接受检索、工具、生成或降级四类状态。
    private static final Set<String> STATUS_STAGES = Set.of("RETRIEVING", "TOOL_CALLING", "GENERATING", "DEGRADED");
    // 按接收顺序保存已经验证通过的事件。
    private final List<RagSseEvent> events = new ArrayList<>();
    // 记录已出现事件 ID，防止同一流中重复标识。
    private final Set<String> eventIds = new HashSet<>();
    // 保存尚未返回结果的工具调用 ID，确保结果一一配对。
    private final Set<String> pendingToolCalls = new HashSet<>();
    // 标记是否已经发出 done 或 error，终态后禁止追加。
    private boolean terminal;
    // 标记检索阶段状态已出现，约束后续 retrieval 事件顺序。
    private boolean retrievalStatusSeen;
    // 标记检索结果已出现，后续工具和生成依赖该前提。
    private boolean retrievalSeen;
    // 标记当前已进入工具阶段。
    private boolean toolCalling;
    // 标记生成阶段已开始，禁止再次检索或工具调用。
    private boolean generating;
    // 引用输出开始后禁止继续输出 token，保持客户端组装顺序。
    private boolean citationsStarted;

    // 校验事件结构和阶段转换后追加，失败时拒绝破坏协议顺序的事件。
    public void append(RagSseEvent event) {
        // 先检查 ID、载荷、类型必填字段与敏感信息。
        validateEvent(event);
        // 流已结束时不能再接收任何后续事件。
        if (terminal) {
            // 用状态冲突报告终态后追加，避免客户端误认为还有新回复。
            throw conflict("A terminal SSE event has already been emitted.");
        }
        // 首事件使用单独规则建立流的接纳状态。
        if (events.isEmpty()) {
            // 第一个事件必须为 accepted，且序号必须为零。
            if (event.type() != RagSseEventType.ACCEPTED || event.sequence() != 0) {
                // 首事件不符合协议时拒绝整次追加。
                throw conflict("The first SSE event must be accepted with sequence 0.");
            }
        // 已有事件时检查严格递增序号及 accepted 唯一性。
        } else {
            // 获取上一条已接收事件作为序号比较基准。
            RagSseEvent previous = events.get(events.size() - 1);
            // 新事件序号必须严格大于上一条，不接受重复或倒序。
            if (event.sequence() <= previous.sequence()) {
                // 乱序事件会破坏重放和客户端拼接，因此返回状态冲突。
                throw conflict("SSE sequence must increase strictly.");
            }
            // accepted 只能出现一次，不能在流中重新接纳。
            if (event.type() == RagSseEventType.ACCEPTED) {
                // 拒绝重复 accepted，保持会话和消息身份不被替换。
                throw conflict("accepted may only be emitted once as the first event.");
            }
        }
        // 按事件类型验证业务阶段转换，并更新相应阶段标志。
        validateTransition(event);
        // 结构和顺序均通过后登记唯一事件 ID。
        eventIds.add(event.eventId());
        // 把已验证事件加入历史，供快照或传输使用。
        events.add(event);
        // done 或 error 到来时将流标记为终态。
        terminal = event.type().terminal();
    }

    // 返回当前已接收事件的不可变列表快照。
    public List<RagSseEvent> snapshot() {
        // 调用方不能通过返回列表改变流的历史顺序。
        return List.copyOf(events);
    }

    // 供外部判断流是否已经终止。
    public boolean terminal() {
        // 返回状态机保存的终态标记。
        return terminal;
    }

    // 校验事件自身的协议格式，不依赖具体传输层。
    private void validateEvent(RagSseEvent event) {
        // 事件对象必须存在且 eventId 必须是合法 ULID。
        if (event == null || !EVENT_ID.matcher(event.eventId()).matches()) {
            // 用输入校验错误报告非法事件标识。
            throw validation("eventId must be a valid ULID.");
        }
        // 追踪号不可为空白，且格式需符合 ULID。
        if (event.traceId().isBlank() || !ULID.matcher(event.traceId()).matches()) {
            // 拒绝无法关联请求的追踪标识。
            throw validation("traceId must be a valid ULID.");
        }
        // 序号从零开始，不允许负数。
        if (event.sequence() < 0) {
            // 非法负序号作为校验错误返回。
            throw validation("sequence must not be negative.");
        }
        // SSE 必须携带非空数据对象。
        if (event.data() == null) {
            // 拒绝缺少载荷的事件。
            throw validation("SSE data must not be null.");
        }
        // 当前流内的每个事件 ID 必须唯一。
        if (eventIds.contains(event.eventId())) {
            // 重复事件 ID 会使重放游标含糊，因此拒绝。
            throw conflict("SSE eventId must be unique within a stream.");
        }
        // 对嵌套数据递归扫描，防止敏感字段被包在深层容器中。
        rejectSecrets(event.data());
        // 分事件类型检查必填载荷或允许的状态。
        switch (event.type()) {
            // 接纳事件需要公开会话号和消息号。
            case ACCEPTED -> require(event, "sessionId", "messageId");
            // 阶段事件必须携带受控阶段代码，转换顺序在下一阶段单独检查。
            case STATUS -> {
                // 要求提供非空 stage 字段。
                require(event, "stage");
                // stage 必须为字符串，忽略大小写后也要属于受控阶段集合。
                if (!(event.data().get("stage") instanceof String stage)
                        || !STATUS_STAGES.contains(stage.toUpperCase(Locale.ROOT))) {
                    // 拒绝任意或类型不正确的阶段值。
                    throw validation("status.stage is invalid.");
                }
            }
            // 检索事件必须包含结果数和耗时。
            case RETRIEVAL -> require(event, "count", "durationMs");
            // 文本增量必须带片段序号及文本。
            case TOKEN -> require(event, "sequence", "text");
            // 引用必须有序号、来源标识、来源标题和原文摘录。
            case CITATION -> require(event, "index", "sourceId", "sourceTitle", "quote");
            // 工具开始事件要求调用 ID 和工具代码。
            case TOOL_CALL -> require(event, "callId", "toolCode");
            // 工具结果要有调用 ID、执行状态、来源、时间戳和数据。
            case TOOL_RESULT -> require(event, "callId", "status", "source", "timestamp", "data");
            // 完成事件既需完整载荷，也需符合已检索且已生成的阶段前提。
            case DONE -> {
                // 完成事件必须说明完成状态、消息号和总耗时。
                require(event, "status", "messageId", "durationMs");
                // done 只能表达正常完成或降级完成，不能用于失败状态。
                if (!Set.of("COMPLETED", "DEGRADED").contains(String.valueOf(event.data().get("status")))) {
                    // 非法完成状态不能进入终态事件。
                    throw validation("done.status is invalid.");
                }
            }
            // 错误终态需要稳定错误码、安全说明及是否可重试标记。
            case ERROR -> require(event, "code", "message", "retryable");
        }
    }

    // 根据已保存的阶段标记检查事件顺序，并推进状态机。
    private void validateTransition(RagSseEvent event) {
        // 分事件类型检查必填载荷或允许的状态。
        switch (event.type()) {
            // 首事件接纳规则已经在 append 中检查，此处无需额外阶段转换。
            case ACCEPTED -> { }
            // 阶段事件必须携带受控阶段代码，转换顺序在下一阶段单独检查。
            case STATUS -> {
                // 将阶段值统一大写，便于按协议代码比较。
                String stage = String.valueOf(event.data().get("stage")).toUpperCase(Locale.ROOT);
                // 进入检索阶段前不能已经检索或开始生成。
                if ("RETRIEVING".equals(stage)) {
                    // 禁止重复检索状态、检索结果之后再检索，以及生成后回退。
                    if (retrievalStatusSeen || retrievalSeen || generating) {
                        // 检索状态乱序时拒绝追加。
                        throw conflict("RETRIEVING status is out of order.");
                    }
                    // 标记检索状态已出现，允许后续返回 retrieval。
                    retrievalStatusSeen = true;
                // 工具阶段必须接在检索结果之后且生成之前。
                } else if ("TOOL_CALLING".equals(stage)) {
                    // 没有检索结果或已经生成时，不允许进入工具阶段。
                    if (!retrievalSeen || generating) {
                        // 工具阶段前提不满足时报告状态冲突。
                        throw conflict("TOOL_CALLING status is out of order.");
                    }
                    // 标记当前允许登记工具调用及对应结果。
                    toolCalling = true;
                // 进入生成前要求检索完成且所有工具调用都已返回。
                } else if ("GENERATING".equals(stage)) {
                    // 禁止缺失检索、重复进入生成或携带未完成工具调用。
                    if (!retrievalSeen || generating || !pendingToolCalls.isEmpty()) {
                        // 有未完成前置工作时不允许开始生成。
                        throw conflict("GENERATING status is out of order.");
                    }
                    // 标记生成已开始，后续可输出 token 和引用。
                    generating = true;
                    // 离开工具阶段，禁止再接受新的工具调用。
                    toolCalling = false;
                // 剩余合法阶段为 DEGRADED，只能在检索后、生成前出现。
                } else if (!retrievalSeen || generating) {
                    // 降级阶段不符合先后顺序时拒绝。
                    throw conflict("DEGRADED status is out of order.");
                }
            }
            // 返回检索结果时核对检索状态已先出现，并禁止重复结果。
            case RETRIEVAL -> {
                // 检索状态未发、检索已发或已开始生成均不能再发 retrieval。
                if (!retrievalStatusSeen || retrievalSeen || generating) {
                    // 检索结果事件乱序时报告冲突。
                    throw conflict("retrieval event is out of order.");
                }
                // 标记已经返回检索结果，允许工具或生成继续。
                retrievalSeen = true;
            }
            // 登记工具调用时要确保处于工具阶段且调用 ID 未重复。
            case TOOL_CALL -> {
                // 取工具调用标识，关联开始与结果事件。
                String callId = String.valueOf(event.data().get("callId"));
                // 校验工具阶段并原子式记录待返回 ID，重复 ID 也会失败。
                if (!retrievalSeen || !toolCalling || generating || !pendingToolCalls.add(callId)) {
                    // 工具事件阶段不合法或调用 ID 重复时拒绝。
                    throw conflict("tool_call event is out of order or duplicated.");
                }
            }
            // 工具结果必须对应本流中尚未完成的调用。
            case TOOL_RESULT -> {
                // 取工具调用标识，关联开始与结果事件。
                String callId = String.valueOf(event.data().get("callId"));
                // 只有工具阶段允许完成待处理调用；不存在的调用 ID 不可伪造结果。
                if (!retrievalSeen || !toolCalling || generating || !pendingToolCalls.remove(callId)) {
                    // 无法与待完成调用配对的结果拒绝入流。
                    throw conflict("tool_result has no matching pending tool_call.");
                }
            }
            // 模型增量只在生成开始后、引用开始前允许输出。
            case TOKEN -> {
                // 防止生成前输出正文或引用输出后继续改动正文。
                if (!generating || citationsStarted) {
                    // 文本片段乱序时报告状态冲突。
                    throw conflict("token event is out of order.");
                }
            }
            // 引用只能跟随生成阶段输出。
            case CITATION -> {
                // 尚未开始生成的流不能直接给出答案引用。
                if (!generating) {
                    // 引用必须在 GENERATING 阶段之后。
                    throw conflict("citation event must follow GENERATING status.");
                }
                // 首条引用出现后锁定正文增量阶段，后续 token 将被拒绝。
                citationsStarted = true;
            }
            // 完成事件既需完整载荷，也需符合已检索且已生成的阶段前提。
            case DONE -> {
                // done 要求已经有检索结果并进入生成，不能跳过必要阶段。
                if (!retrievalSeen || !generating) {
                    // 缺失检索或生成阶段时不能宣告完成。
                    throw conflict("done event requires retrieval and GENERATING status.");
                }
            }
            // 错误可从任意未终止阶段结束流，允许前置工作失败时及时报告。
            case ERROR -> { }
        }
    }

    // 检查当前事件要求的各个字段存在且非 null。
    private void require(RagSseEvent event, String... keys) {
        // 逐一核对当前事件类型声明的必填字段。
        for (String key : keys) {
            // 缺失键或值为 null 都视为载荷不完整。
            if (!event.data().containsKey(key) || event.data().get(key) == null) {
                // 报告缺失字段名，方便调用方修复事件结构。
                throw validation("SSE data field is required: " + key);
            }
        }
    }

    // 抑制已知泛型转换警告；具体转换仍由代码契约约束。
    @SuppressWarnings("unchecked")
    // 递归扫描 JSON 兼容容器，禁止敏感字段出现在任何层级。
    private void rejectSecrets(Object value) {
        // 对对象结构检查每个键并递归遍历值。
        if (value instanceof java.util.Map<?, ?> map) {
            // 遍历当前对象的全部字段，不能只检查顶层。
            for (var entry : map.entrySet()) {
                // 字段名忽略大小写后与敏感名单比较。
                if (entry.getKey() instanceof String key && SECRET_KEYS.contains(key.toLowerCase(Locale.ROOT))) {
                    // 检测到认证、密钥或提示词等禁止字段就拒绝整条事件。
                    throw validation("SSE data contains a forbidden sensitive field.");
                }
                // 继续检查字段值中的嵌套对象或数组。
                rejectSecrets(entry.getValue());
            }
        // 数组结构也可能嵌套敏感对象，需逐项递归。
        } else if (value instanceof Iterable<?> iterable) {
            // 遍历数组里的每个元素。
            for (Object item : iterable) {
                // 对当前元素重复敏感字段检查。
                rejectSecrets(item);
            }
        }
    }

    // 将事件格式问题转换为统一输入校验错误。
    private ApiException validation(String message) {
        // 保留安全的协议校验说明，供上层映射错误响应。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }

    // 将协议先后顺序及重复事件问题转换为状态冲突。
    private ApiException conflict(String message) {
        // 返回统一状态冲突码，区别于单条事件的格式错误。
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
