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
// 引入 HttpServletResponse，提供时间、集合、数值或传输等基础类型。
import jakarta.servlet.http.HttpServletResponse;
// 引入 HttpStatus，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.http.HttpStatus;
// 引入 CacheControl，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.http.CacheControl;
// 引入 ResponseEntity，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 PostMapping，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.PostMapping;
// 引入 DeleteMapping，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.DeleteMapping;
// 引入 GetMapping，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.GetMapping;
// 引入 PathVariable，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.PathVariable;
// 引入 RequestParam，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.RequestParam;
// 引入 RequestBody，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.RequestBody;
// 引入 RequestMapping，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入 RestController，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.RestController;

// 注册 REST 控制器，方法返回值交由 Spring 写入 HTTP 响应。
@RestController
// 设置本控制器统一的 HTTP 路由前缀。
@RequestMapping(ApiPaths.BASE + "/assistant/sessions")
// 对外提供会话创建、列表、消息、软删除和访客认领，所有读写都附带所有者身份。
public class RagSessionController {

    // 执行会话生命周期、消息读取和所有权转交。
    private final RagConversationService conversationService;
    // 从请求解析登录或访客身份，并在创建时可建立访客凭据。
    private final RagConversationOwnerResolver ownerResolver;

    // 注入会话服务与所有者解析器。
    public RagSessionController(RagConversationService conversationService,
            RagConversationOwnerResolver ownerResolver) {
        // 保存会话业务服务。
        this.conversationService = conversationService;
        // 保存身份解析依赖。
        this.ownerResolver = ownerResolver;
    }

    // 把下方方法绑定到此 HTTP 动词与路径，执行对应读取或写入操作。
    @PostMapping
    // 接受可缺省请求体，创建会话并返回 201。
    public ResponseEntity<ApiResponse<RagSessionResponse>> create(
            @Valid @RequestBody(required = false) CreateRagSessionRequest request,
            HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        // 请求体缺省时使用空商品和空标题，后续服务统一补默认值。
        CreateRagSessionRequest safeRequest = request == null
                ? new CreateRagSessionRequest(null, null) : request;
        // 解析或签发会话所有者，再创建指定商品和标题的会话。
        var session = conversationService.createSession(ownerResolver.resolve(httpRequest, httpResponse),
                safeRequest.productId(), safeRequest.title());
        // 使用 Created 状态及禁止缓存响应，避免共享缓存保存身份相关数据。
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                // 转为公开会话响应，不暴露数据库内部所有权字段。
                .body(ApiResponse.ok(RagSessionResponse.from(session)));
    }

    // 把下方方法绑定到此 HTTP 动词与路径，执行对应读取或写入操作。
    @GetMapping
    // 接收数量上限，列出请求所有者的有效会话。
    public ResponseEntity<ApiResponse<RagSessionPageResponse>> list(
            @RequestParam(defaultValue = "20") int limit,
            HttpServletRequest httpRequest) {
        // 只解析已有身份，不因列表查询新建访客凭据。
        var sessions = conversationService.listSessions(ownerResolver.resolveExisting(httpRequest), limit);
        // 返回禁止缓存的标准成功响应。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                // 把领域会话转换为分页响应。
                .body(ApiResponse.ok(RagSessionPageResponse.from(sessions, limit)));
    }

    // 把下方方法绑定到此 HTTP 动词与路径，执行对应读取或写入操作。
    @GetMapping("/{sessionId}/messages")
    // 按公开会话号及 limit 读取历史消息，服务层检查会话归属。
    public ResponseEntity<ApiResponse<RagMessagePageResponse>> messages(
            // 所属会话标识，连接消息与会话。
            @PathVariable String sessionId,
            @RequestParam(defaultValue = "50") int limit,
            HttpServletRequest httpRequest) {
        // 把当前所有者一并传给消息查询，防止仅凭会话号越权读取。
        var messages = conversationService.listMessages(sessionId,
                ownerResolver.resolveExisting(httpRequest), limit);
        // 返回禁止缓存的标准成功响应。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(RagMessagePageResponse.from(messages, limit)));
    }

    // 把下方方法绑定到此 HTTP 动词与路径，执行对应读取或写入操作。
    @DeleteMapping("/{sessionId}")
    // 软删除当前所有者的指定会话，不直接物理删除消息。
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable String sessionId,
            HttpServletRequest httpRequest) {
        // 用请求所有者限制删除目标，具体状态变更由服务层处理。
        conversationService.deleteSession(sessionId, ownerResolver.resolveExisting(httpRequest));
        // 返回禁止缓存的标准成功响应。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(null));
    }

    // 把下方方法绑定到此 HTTP 动词与路径，执行对应读取或写入操作。
    @PostMapping("/{sessionId}/claim")
    // 在进入方法前检查表达式要求的登录或权限条件，业务层仍会复核当前授权。
    @PreAuthorize("isAuthenticated()")
    // 将当前访客会话转交给已登录用户；入口要求已认证。
    public ResponseEntity<ApiResponse<Void>> claim(@PathVariable String sessionId,
            HttpServletRequest httpRequest) {
        // 同时取得原访客凭据和目标登录身份，服务层完成受控认领。
        conversationService.claimSession(sessionId, ownerResolver.resolveGuestOwner(httpRequest),
                ownerResolver.requireAuthenticatedOwner());
        // 返回禁止缓存的标准成功响应。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(null));
    }
}
