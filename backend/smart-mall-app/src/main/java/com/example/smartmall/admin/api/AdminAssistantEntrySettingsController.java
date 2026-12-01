// 声明AI 助手入口开关配置所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.api;

// 引入 AssistantEntrySettingsService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.AssistantEntrySettingsService;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.*;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.*;
// 引入 AssistantEntryFlags：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.AssistantEntryFlags;
// 引入 JsonParser：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.core.JsonParser;
// 引入 *：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.*;
// 引入 *：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.*;
// 引入 PreAuthorize：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 MultiValueMap，用于本文件的类型声明与实现依赖。
import org.springframework.util.MultiValueMap;
// 引入 *：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.*;

// 注册 REST 控制器，由 Spring 将返回对象序列化为 HTTP 响应。
@RestController
// 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
@RequestMapping(ApiPaths.ADMIN+"/platform/assistant-entry-settings")
// 进入接口前由 Spring Security 校验这里声明的访问权限。
@PreAuthorize("hasAuthority('config:manage')")
// AI 助手入口开关配置：接收 HTTP 参数，调用应用服务并构造响应。
public class AdminAssistantEntrySettingsController {
    // 约定 JSON：复用严格 JSON 读取器，拒绝重复字段、额外尾随数据或不合类型的值。
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class).with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    // 声明AI 助手入口开关配置应用服务依赖，由构造器注入后供业务使用。
    private final AssistantEntrySettingsService service;
    // 通过构造器接收AI 助手入口开关配置所需依赖，并保存供后续业务调用。
    public AdminAssistantEntrySettingsController(AssistantEntrySettingsService service){this.service=service;}
    // 从请求体、查询串或路径绑定下方接口参数。
    @GetMapping public ResponseEntity<ApiResponse<AssistantEntrySettingsService.Snapshot>> read(@RequestParam MultiValueMap<String,String> query){if(!query.isEmpty())throw invalid();return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.read()));}
    // 从请求体、查询串或路径绑定下方接口参数。
    @PostMapping(consumes="application/json") public ResponseEntity<ApiResponse<AssistantEntrySettingsService.Effective>> publish(@RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        // 若数据长度、数量或结构不符合当前约束，立即返回或拒绝继续处理。
        if(!query.isEmpty()||body==null||body.length()>512)throw invalid();JsonNode n;
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try{n=JSON.readTree(body);}catch(java.io.IOException e){throw invalid();}
        // 若实际版本不匹配调用方预期，或条件更新已被其他请求抢先完成，立即返回或拒绝继续处理。
        if(n==null||!n.isObject()||n.size()!=5||!bool(n.get("confirmed"))||!n.get("confirmed").booleanValue()||!integer(n.get("expectedVersion"))||!bool(n.get("aiChat"))||!bool(n.get("aiGuide"))||!bool(n.get("guestAiChat")))throw invalid();
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.publish(n.get("expectedVersion").intValue(),new AssistantEntryFlags(n.get("aiChat").booleanValue(),n.get("aiGuide").booleanValue(),n.get("guestAiChat").booleanValue()))));
    }
    // 校验 JSON 值必须是真正的布尔值。
    private boolean bool(JsonNode n){return n!=null&&n.isBoolean();}
    // 校验 JSON 值必须是可转换为 int 的整数。
    private boolean integer(JsonNode n){return n!=null&&n.isIntegralNumber()&&n.canConvertToInt();}
    // 构造输入参数校验失败错误。
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Only confirmed=true, expectedVersion and the three boolean entry flags are accepted without query parameters.");}
}
