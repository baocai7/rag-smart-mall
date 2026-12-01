// 声明知识检索阈值与召回数量配置所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.api;

// 引入 KnowledgeRetrievalSettingsService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.KnowledgeRetrievalSettingsService;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.*;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.*;
// 引入 KnowledgeRetrievalSettings：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.KnowledgeRetrievalSettings;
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
@RequestMapping(ApiPaths.ADMIN+"/platform/knowledge-retrieval-settings")
// 进入接口前由 Spring Security 校验这里声明的访问权限。
@PreAuthorize("hasAuthority('config:manage')")
// 知识检索阈值与召回数量配置：接收 HTTP 参数，调用应用服务并构造响应。
public class AdminKnowledgeRetrievalSettingsController {
    // 约定 JSON：复用严格 JSON 读取器，拒绝重复字段、额外尾随数据或不合类型的值。
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class)
            // 启用此 JSON 读取选项，严格约束数值精度、重复键或尾随内容。
            .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            // 启用此 JSON 读取选项，严格约束数值精度、重复键或尾随内容。
            .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    // 声明知识检索阈值与召回数量配置应用服务依赖，由构造器注入后供业务使用。
    private final KnowledgeRetrievalSettingsService service;
    // 通过构造器接收知识检索阈值与召回数量配置所需依赖，并保存供后续业务调用。
    public AdminKnowledgeRetrievalSettingsController(KnowledgeRetrievalSettingsService service){this.service=service;}
    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @GetMapping
    // 读取知识检索阈值与召回数量配置并组织返回快照。
    public ResponseEntity<ApiResponse<KnowledgeRetrievalSettingsService.Snapshot>> read(@RequestParam MultiValueMap<String,String> query){
        // 若统一 API 响应及其 HTTP 状态，立即返回或拒绝继续处理。
        if(!query.isEmpty())throw invalid();return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.read()));
    }
    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PostMapping(consumes="application/json")
    // 检查预期版本，发布知识检索阈值与召回数量配置并记录变更审计。
    public ResponseEntity<ApiResponse<KnowledgeRetrievalSettingsService.Effective>> publish(@RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        // 若数据长度、数量或结构不符合当前约束，立即返回或拒绝继续处理。
        if(!query.isEmpty() || body==null || body.length()>1024)throw invalid();
        // 取得JSON 文本解析出的树节点，保存为解析中的数值或 JSON 节点供后续使用。
        JsonNode n;try{n=JSON.readTree(body);}catch(java.io.IOException ex){throw invalid();}
        // 若JSON 为空或不是约定的对象结构，进入此分支处理。
        if(n==null || !n.isObject() || n.size()!=5 || !n.has("confirmed") || !n.get("confirmed").isBoolean() || !n.get("confirmed").booleanValue()
                // 继续以或组合条件：实际版本不匹配调用方预期，或条件更新已被其他请求抢先完成。
                || !integer(n.get("expectedVersion")) || !integer(n.get("bm25TopK")) || !integer(n.get("knnTopK")) || !n.has("similarityThreshold") || !n.get("similarityThreshold").isNumber())throw invalid();
        // 声明settings，用于当前请求、记录组件或方法参数传递。
        KnowledgeRetrievalSettings settings;
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try{settings=new KnowledgeRetrievalSettings(n.get("similarityThreshold").decimalValue(),n.get("bm25TopK").intValue(),n.get("knnTopK").intValue());}
        // 捕获本次处理失败，执行下方错误转换、失败标记或资源清理。
        catch(IllegalArgumentException ex){throw invalid();}
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.publish(n.get("expectedVersion").intValue(),settings)));
    }
    // 校验 JSON 值必须是可转换为 int 的整数。
    private boolean integer(JsonNode n){return n!=null && n.isIntegralNumber() && n.canConvertToInt();}
    // 构造输入参数校验失败错误。
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Only confirmed=true, expectedVersion, similarityThreshold, bm25TopK, knnTopK are accepted without query parameters.");}
}
