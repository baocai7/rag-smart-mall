// 声明AI 助手可用能力所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.api;

// 引入 AssistantEntrySettingsService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.AssistantEntrySettingsService;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.*;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.*;
// 引入 AssistantEntryFlags：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.AssistantEntryFlags;
// 引入 *：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.*;
// 引入 MultiValueMap，用于本文件的类型声明与实现依赖。
import org.springframework.util.MultiValueMap;
// 引入 *：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.*;

/** Public projection of entry switches only; it does not assert provider health. */
// 注册 REST 控制器，由 Spring 将返回对象序列化为 HTTP 响应。
@RestController
// 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
@RequestMapping(ApiPaths.BASE+"/assistant/capabilities")
// AI 助手可用能力：接收 HTTP 参数，调用应用服务并构造响应。
public class AssistantCapabilitiesController {
    // 声明AI 助手入口开关配置应用服务依赖，由构造器注入后供业务使用。
    private final AssistantEntrySettingsService service;
    // 通过构造器接收AI 助手可用能力所需依赖，并保存供后续业务调用。
    public AssistantCapabilitiesController(AssistantEntrySettingsService service){this.service=service;}
    // 从请求体、查询串或路径绑定下方接口参数。
    @GetMapping public ResponseEntity<ApiResponse<AssistantEntryFlags>> read(@RequestParam MultiValueMap<String,String> query){
        // 若ApiException 异常对象，立即返回或拒绝继续处理。
        if(!query.isEmpty())throw new ApiException(ErrorCode.VALIDATION_FAILED,"Assistant capabilities do not accept query parameters.");
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.capabilities()));
    }
}
