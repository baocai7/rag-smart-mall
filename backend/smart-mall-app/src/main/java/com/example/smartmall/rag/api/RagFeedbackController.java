package com.example.smartmall.rag.api;

// 引入 RagConversationOwnerResolver，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.application.RagConversationOwnerResolver;
// 引入 RagConversationService，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.application.RagConversationService;
// 引入 ApiPaths，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 Valid，提供输入字段的格式与长度校验。
import jakarta.validation.Valid;
// 引入 HttpServletRequest，提供时间、集合、数值或传输等基础类型。
import jakarta.servlet.http.HttpServletRequest;
// 引入 CacheControl，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.http.CacheControl;
// 引入 ResponseEntity，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.http.ResponseEntity;
// 引入 PostMapping，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.PostMapping;
// 引入 RequestBody，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.RequestBody;
// 引入 RequestMapping，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入 RestController，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.RestController;

// 注册 REST 控制器，方法返回值交由 Spring 写入 HTTP 响应。
@RestController
// 设置本控制器统一的 HTTP 路由前缀。
@RequestMapping(ApiPaths.BASE + "/assistant/feedback")
// 接收对助手消息的评分反馈，利用当前所有者限定可反馈的消息范围。
public class RagFeedbackController {

    // 负责验证消息归属并保存评分、原因和评论。
    private final RagConversationService conversationService;
    // 从 HTTP 请求提取已存在的会话所有者。
    private final RagConversationOwnerResolver ownerResolver;

    // 注入反馈业务服务与身份解析依赖。
    public RagFeedbackController(RagConversationService conversationService,
            RagConversationOwnerResolver ownerResolver) {
        // 保存消息与反馈服务。
        this.conversationService = conversationService;
        // 保存身份解析器。
        this.ownerResolver = ownerResolver;
    }

    // 把下方方法绑定到此 HTTP 动词与路径，执行对应读取或写入操作。
    @PostMapping
    // 对已校验的反馈请求执行保存并返回公开反馈数据。
    public ResponseEntity<ApiResponse<RagFeedbackResponse>> create(
            @Valid @RequestBody CreateRagFeedbackRequest request, HttpServletRequest httpRequest) {
        // 传入消息号、当前所有者及用户反馈内容，由服务校验可操作性。
        var feedback = conversationService.saveFeedback(request.messageId(),
                ownerResolver.resolveExisting(httpRequest), request.rating(), request.reason(), request.comment());
        // 反馈属于身份相关数据，成功响应明确禁止缓存。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                // 将领域反馈对象转换为安全公开的 API 响应。
                .body(ApiResponse.ok(RagFeedbackResponse.from(feedback)));
    }
}
