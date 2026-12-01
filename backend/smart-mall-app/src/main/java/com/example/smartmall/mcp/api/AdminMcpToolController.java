// 声明 com.example.smartmall.mcp.api 包，归属接口适配层，接收请求并转换响应。
package com.example.smartmall.mcp.api;

// 引入 McpToolRegistryService，用于项目内模块类型。
import com.example.smartmall.mcp.application.McpToolRegistryService;
// 引入 ApiPaths，用于项目内模块类型。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse，用于项目内模块类型。
import com.example.smartmall.shared.api.ApiResponse;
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
@RequestMapping(ApiPaths.ADMIN + "/mcp")
// 在进入方法前执行声明的角色或权限表达式。
@PreAuthorize("hasAuthority('config:manage')")
// 向有权限的管理用户返回工具注册信息，并禁止缓存这类管理数据。
public class AdminMcpToolController {
    // 保存业务服务（McpToolRegistryService）；由构造器或依赖注入提供。
    private final McpToolRegistryService service;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public AdminMcpToolController(McpToolRegistryService service) {
        // 保存业务服务，供当前对象后续方法使用。
        this.service = service;
    }

    // 把 HTTP GET 请求映射到当前读取方法。
    @GetMapping("/tools")
    // 读取工具注册信息并转换为管理端响应，返回 no-store 缓存策略。
    public ResponseEntity<ApiResponse<List<ToolResponse>>> tools(
            // 从请求查询参数绑定当前方法参数。
            @RequestParam(required = false) String roleCode) {
        // 返回 `ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.list(roleCode).stream().…`，作为当前方法的处理结果。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                // 通过 `.body(ApiResponse.ok(service.list(roleCode).stream()` 配置或转换当前链中的结果。
                .body(ApiResponse.ok(service.list(roleCode).stream()
                // 将每个元素转换为 lambda 或方法引用指定的新结构。
                .map(ToolResponse::from).toList()));
    }

    // 声明 ToolResponse record 类型，字段与方法由下方结构定义。
    public record ToolResponse(String id, String toolCode, String name, String description,
            // 定义记录字段 readonly（只读标记），类型为 boolean。
            boolean readonly, String status, int versionNo, String inputSchema,
            // 定义记录字段 outputSchema（输出约束），类型为 String。
            String outputSchema, String endpointCode, int timeoutMs, int retryLimit,
            // 定义记录字段 concurrencyLimit（并发上限），类型为 int。
            int concurrencyLimit, int cacheTtlSeconds, String redactionRulesJson,
            // 定义记录字段 roleCodes（角色编码列表），类型为 List<String>。
            List<String> roleCodes) {
        // 将传入对象转换为当前层使用的结果结构，逐项映射所需字段。
        static ToolResponse from(McpToolRegistryService.Tool tool) {
            // 创建并返回 ToolResponse 结果，字段值由当前表达式给出。
            return new ToolResponse(Long.toUnsignedString(tool.id()), tool.toolCode(), tool.name(),
                    // 通过 `tool.description(), tool.readonly(), tool.toolStatus(), tool.versionNo(),` 完成当前依赖调用或数据转换。
                    tool.description(), tool.readonly(), tool.toolStatus(), tool.versionNo(),
                    // 读取输入约束，用于当前调用的参数或返回值。
                    tool.inputSchema(), tool.outputSchema(), tool.endpointCode(), tool.timeoutMs(),
                    // 读取重试次数上限，用于当前调用的参数或返回值。
                    tool.retryLimit(), tool.concurrencyLimit(), tool.cacheTtlSeconds(),
                    // 读取脱敏规则，用于当前调用的参数或返回值。
                    tool.redactionRulesJson(), tool.roleCodes());
        }
    }
}
