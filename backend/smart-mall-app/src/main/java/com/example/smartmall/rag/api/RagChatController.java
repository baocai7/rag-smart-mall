package com.example.smartmall.rag.api;

// 引入 RagChatStreamService，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.application.RagChatStreamService;
// 引入 RagConversationOwnerResolver，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.application.RagConversationOwnerResolver;
// 引入 GuideChatStreamService，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.application.GuideChatStreamService;
// 引入 ApiPaths，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 AssistantEntryGate，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.model.AssistantEntryGate;
// 引入 AssistantRequestRateGate，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.model.AssistantRequestRateGate;
// 引入 HttpServletRequest，提供时间、集合、数值或传输等基础类型。
import jakarta.servlet.http.HttpServletRequest;
// 引入 HttpServletResponse，提供时间、集合、数值或传输等基础类型。
import jakarta.servlet.http.HttpServletResponse;
// 引入 Valid，提供输入字段的格式与长度校验。
import jakarta.validation.Valid;
// 引入 MediaType，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.http.MediaType;
// 引入 PostMapping，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.PostMapping;
// 引入 GetMapping，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.GetMapping;
// 引入 PathVariable，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.PathVariable;
// 引入 RequestHeader，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.RequestHeader;
// 引入 RequestBody，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.RequestBody;
// 引入 RequestMapping，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入 RestController，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.RestController;
// 引入 SseEmitter，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Public guest-or-user entry point for the assistant stream. */
// 注册 REST 控制器，方法返回值交由 Spring 写入 HTTP 响应。
@RestController
// 设置本控制器统一的 HTTP 路由前缀。
@RequestMapping(ApiPaths.BASE + "/assistant")
// 助手流式 HTTP 入口：按 guideTurn 分流普通 RAG 与导购，并提供所有者授权后的 SSE 回放。
public class RagChatController {

    // 普通 RAG 流与回放服务。
    private final RagChatStreamService chatStreamService;
    // 从请求解析已存在的用户或访客所有者。
    private final RagConversationOwnerResolver ownerResolver;
    // 带导购轮次承诺的流式入口。
    private final GuideChatStreamService guideStreams;
    // 请求入口开关，区分普通聊天与导购能力是否开放。
    private final AssistantEntryGate entries;
    // 发送生成请求前的入口限流检查。
    private final AssistantRequestRateGate rates;

    // 接收普通流、所有者解析、导购流及入口约束；简化构造器为显式测试调用提供默认门禁。
    public RagChatController(RagChatStreamService chatStreamService,
            RagConversationOwnerResolver ownerResolver,GuideChatStreamService guideStreams) {
        // 简化构造器委托到允许所有入口的测试装配。
        this(chatStreamService,ownerResolver,guideStreams,AssistantEntryGate.allowAll());
    }

    // 接收普通流、所有者解析、导购流及入口约束；简化构造器为显式测试调用提供默认门禁。
    public RagChatController(RagChatStreamService chatStreamService,
            RagConversationOwnerResolver ownerResolver,GuideChatStreamService guideStreams,AssistantEntryGate entries) {
        // 未传入限流门禁的构造方式使用显式允许实现。
        this(chatStreamService,ownerResolver,guideStreams,entries,AssistantRequestRateGate.allowAll());
    }

    // 标记 Spring 正式装配使用的构造器，注入受管理依赖。
    @org.springframework.beans.factory.annotation.Autowired
    // 接收普通流、所有者解析、导购流及入口约束；简化构造器为显式测试调用提供默认门禁。
    public RagChatController(RagChatStreamService chatStreamService,
            RagConversationOwnerResolver ownerResolver,GuideChatStreamService guideStreams,AssistantEntryGate entries,
            AssistantRequestRateGate rates) {
        // 保存普通 RAG 流服务。
        this.chatStreamService = chatStreamService;
        // 保存请求身份解析器。
        this.ownerResolver = ownerResolver;
        // 保存导购流服务。
        this.guideStreams = guideStreams;
        // 保存已装配的功能入口门禁。
        this.entries = entries;
        // 保存请求速率门禁。
        this.rates = rates;
    }

    // 把下方方法绑定到此 HTTP 动词与路径，执行对应读取或写入操作。
    @PostMapping(value = "/chat/stream", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    // 校验请求体后接收 SSE 聊天请求；HTTP 请求和响应供底层解析或签发访客身份。
    public SseEmitter stream(@Valid @RequestBody ChatStreamRequest request,
            HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        // 按是否携带 guideTurn 检查对应生成入口是否允许使用。
        entries.check(request.guideTurn()!=null);
        // 基于请求远端地址做入口请求速率限制。
        rates.check(httpRequest.getRemoteAddr());
        // 未携带导购轮次走普通 RAG；携带时交给导购流服务。
        return request.guideTurn()==null ? chatStreamService.open(request, httpRequest, httpResponse)
                : guideStreams.open(request,httpRequest,httpResponse);
    }

    // 把下方方法绑定到此 HTTP 动词与路径，执行对应读取或写入操作。
    @GetMapping(value = "/chat/stream/{traceId}/replay", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    // 按 traceId 和可选 Last-Event-ID 重连，只回放当前所有者可访问的流。
    public SseEmitter replay(@PathVariable String traceId,
            @RequestHeader(value = "Last-Event-ID", required = false) String lastEventId,
            HttpServletRequest httpRequest) {
        // 先解析已存在身份，再由服务层验证归属和回放窗口。
        return chatStreamService.replay(traceId, lastEventId,
                ownerResolver.resolveExisting(httpRequest));
    }
}
