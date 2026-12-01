package com.example.smartmall.rag.api;

// 引入 CorsProperties，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.bootstrap.security.CorsProperties;
// 引入 GuideStateService，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.application.GuideStateService;
// 引入 RagConversationOwnerResolver，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.application.RagConversationOwnerResolver;
// 引入 ConversationOwner，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入 GuideSlots，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.domain.GuideSlots;
// 引入 GuideStateSnapshot，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.domain.GuideStateSnapshot;
// 引入 ApiPaths，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 ApiException，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 HttpServletRequest，提供时间、集合、数值或传输等基础类型。
import jakarta.servlet.http.HttpServletRequest;
// 引入 CacheControl，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.http.CacheControl;
// 引入 ResponseEntity，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.http.ResponseEntity;
// 引入 *，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.*;

// 注册 REST 控制器，方法返回值交由 Spring 写入 HTTP 响应。
@RestController
// 设置本控制器统一的 HTTP 路由前缀。
@RequestMapping(ApiPaths.BASE+"/assistant/sessions/{sessionId}/guide-state")
// 读取、整体替换和重置会话导购偏好；访客写入额外要求可信 Origin。
public class RagGuideStateController {
    // 执行版本比较、短期偏好替换与重置。
    private final GuideStateService service;
    // 确定当前请求对会话的所有权身份。
    private final RagConversationOwnerResolver owners;
    // 提供允许的来源列表，保护访客写操作。
    private final CorsProperties cors;
    // 注入状态服务、所有者解析器及可信来源配置。
    public RagGuideStateController(GuideStateService service,RagConversationOwnerResolver owners,CorsProperties cors){this.service=service;this.owners=owners;this.cors=cors;}
    // 按会话号读取当前所有者的导购状态。
    @GetMapping public ResponseEntity<ApiResponse<GuideStateSnapshot>> read(@PathVariable String sessionId,HttpServletRequest request){
        // 只使用已有所有者凭据读取，不新建访客身份。
        return response(service.read(sessionId,owners.resolveExisting(request)));
    }
    // 整体替换偏好；请求需携带客户端预期状态版本。
    @PutMapping public ResponseEntity<ApiResponse<GuideStateSnapshot>> replace(@PathVariable String sessionId,
            @RequestBody ReplaceRequest body,HttpServletRequest request){
        // 写前验证来源与所有权，再以 expectedRevision 防止覆盖并发更新。
        return response(service.replaceSlots(sessionId,writer(request),body.expectedRevision(),body.guideSlots()));
    }
    // 重置导购状态，仍需提供预期版本以隔离旧请求。
    @PostMapping("/reset") public ResponseEntity<ApiResponse<GuideStateSnapshot>> reset(@PathVariable String sessionId,
            @RequestBody ResetRequest body,HttpServletRequest request){
        // 使用受验证的写入身份及版本执行重置。
        return response(service.reset(sessionId,writer(request),body.expectedRevision()));
    }
    // 为写操作解析所有者，并对访客额外校验来源。
    private ConversationOwner writer(HttpServletRequest request){
        // 使用现有登录身份或访客凭据，不默默生成新所有者。
        var owner=owners.resolveExisting(request);
        // 读取浏览器 Origin 请求头，作为访客写入的来源校验依据。
        String origin=request.getHeader("Origin");
        // 访客必须提供且命中可信来源，降低跨站写入风险。
        if (owner.isGuest() && (origin==null || !cors.allowedOrigins().contains(origin))) {
            // 来源不可信时拒绝写入，不调用状态服务修改偏好。
            throw new ApiException(ErrorCode.ACCESS_DENIED,"A trusted Origin is required for guest guide writes.");
        }
        // 返回已经通过写入来源约束的会话身份。
        return owner;
    }
    // 统一包装导购状态响应。
    private ResponseEntity<ApiResponse<GuideStateSnapshot>> response(GuideStateSnapshot state){
        // 禁止缓存身份相关的短期导购状态。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(state));
    }
    // 替换输入包含预期版本及完整新偏好，空字段处理由领域校验约束。
    // 字段 expectedRevision：客户端所见状态版本，防止覆盖较新的导购状态。
    // 字段 guideSlots：当前短期偏好槽位。
    public record ReplaceRequest(String expectedRevision,GuideSlots guideSlots){}
    // 重置输入只需携带客户端已读到的状态版本。
    // 字段 expectedRevision：客户端所见状态版本，防止覆盖较新的导购状态。
    public record ResetRequest(String expectedRevision){}
}
