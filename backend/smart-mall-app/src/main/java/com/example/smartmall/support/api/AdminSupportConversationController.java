// 声明 com.example.smartmall.support.api 包，归属接口适配层，接收请求并转换响应。
package com.example.smartmall.support.api;

// 引入 ApiPaths，用于项目内模块类型。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse，用于项目内模块类型。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 SupportConversationQueryService，用于项目内模块类型。
import com.example.smartmall.support.application.SupportConversationQueryService;
// 引入 SupportConversationPage，用于项目内模块类型。
import com.example.smartmall.support.domain.SupportConversationPage;
// 引入 LocalDateTime，用于时间表示与可替换时钟。
import java.time.LocalDateTime;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 CacheControl，用于Spring 框架组件与集成接口。
import org.springframework.http.CacheControl;
// 引入 ResponseEntity，用于Spring 框架组件与集成接口。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize，用于Spring 框架组件与集成接口。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 GetMapping，用于Spring 框架组件与集成接口。
import org.springframework.web.bind.annotation.GetMapping;
// 引入 RequestMapping，用于Spring 框架组件与集成接口。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入 RequestParam，用于Spring 框架组件与集成接口。
import org.springframework.web.bind.annotation.RequestParam;
// 引入 RestController，用于Spring 框架组件与集成接口。
import org.springframework.web.bind.annotation.RestController;

// 把当前类型注册为返回响应数据的 MVC 控制器。
@RestController
// 声明接口路径前缀或请求映射。
@RequestMapping(ApiPaths.ADMIN + "/cs/conversations")
// 在进入方法前执行声明的角色或权限表达式。
@PreAuthorize("hasAuthority('cs-conversation:read')")
// 接收客服会话队列的筛选参数，返回由服务层授权和查询后的结构化摘要。
public class AdminSupportConversationController {
    // 保存业务服务（SupportConversationQueryService）；由构造器或依赖注入提供。
    private final SupportConversationQueryService service;
    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public AdminSupportConversationController(SupportConversationQueryService service) { this.service = service; }

    // 把 HTTP GET 请求映射到当前读取方法。
    @GetMapping
    // 执行客服队列测试的统一列表调用，使用当前测试筛选参数。
    public ResponseEntity<ApiResponse<PageResponse>> list(
            // 从请求查询参数绑定当前方法参数。
            @RequestParam(required=false) String from, @RequestParam(required=false) String to,
            // 从请求查询参数绑定当前方法参数。
            @RequestParam(required=false) String intent, @RequestParam(required=false) String satisfaction,
            // 从请求查询参数绑定当前方法参数。
            @RequestParam(required=false) String knowledgeHit, @RequestParam(required=false) String toolFailed,
            // 从请求查询参数绑定当前方法参数。
            @RequestParam(required=false) String status, @RequestParam(required=false) String page,
            // 从请求查询参数绑定当前方法参数。
            @RequestParam(required=false) String size) {
        // 计算结果（var）：`service.list(from, to, intent, satisfaction, knowledgeHit, toolFailed, status, page, size)`。
        var result = service.list(from, to, intent, satisfaction, knowledgeHit, toolFailed, status, page, size);
        // 返回 `ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(new PageResponse(result.items().…`，作为当前方法的处理结果。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(new PageResponse(
                // 传入方法引用 result.items().stream().map(ItemResponse::from).toList(), result.total(), result.page(), result.siz…，供当前回调或流操作调用。
                result.items().stream().map(ItemResponse::from).toList(), result.total(), result.page(), result.size())));
    }
    // 统一分页结果，防御性复制数据项并校验页码、页大小和总数。
    public record PageResponse(List<ItemResponse> items, long total, int page, int size) { }
    // 声明 ItemResponse record 类型，字段与方法由下方结构定义。
    public record ItemResponse(String sessionNo, String status, boolean aiPaused, LocalDateTime lastMessageAt,
            // 定义记录字段 intent（intent），类型为 String。
            String intent, String traceStatus, String satisfaction, Boolean knowledgeHit, Boolean toolFailed,
            // 定义记录字段 maskedSummary（maskedSummary），类型为 String。
            String maskedSummary) {
        // 将传入对象转换为当前层使用的结果结构，逐项映射所需字段。
        static ItemResponse from(SupportConversationPage.Item item) {
            // Summary is built from bounded status codes, never from title or untrusted conversation text.
            // 计算summary（String）：`item.intent() + " / " + item.status() + " / " + item.satisfaction()`。
            String summary = item.intent() + " / " + item.status() + " / " + item.satisfaction();
            // 创建并返回 ItemResponse 结果，字段值由当前表达式给出。
            return new ItemResponse(item.sessionNo(), item.status(), item.aiPaused(), item.lastMessageAt(),
                    // 通过 `item.intent(), item.traceStatus(), item.satisfaction(), item.knowledgeHit(), item.toolFailed(), summary)` 完成当前依赖调用或数据转换。
                    item.intent(), item.traceStatus(), item.satisfaction(), item.knowledgeHit(), item.toolFailed(), summary);
        }
    }
}
