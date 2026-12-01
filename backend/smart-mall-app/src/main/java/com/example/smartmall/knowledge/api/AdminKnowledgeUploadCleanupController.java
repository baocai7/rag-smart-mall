// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 OwnedKnowledgeUploadCleanupService：以当前知识管理员作为上传所有者，提供有限清理列表、详情和显式清理入口。
import com.example.smartmall.knowledge.application.OwnedKnowledgeUploadCleanupService;
// 引入 *：文件模块业务服务与内部结果类型。
import com.example.smartmall.file.application.KnowledgeUploadCleanupTransactions.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.api.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 JsonParser：严格 JSON 解析与请求字段校验。
import com.fasterxml.jackson.core.JsonParser;
// 引入 *：严格 JSON 解析与请求字段校验。
import com.fasterxml.jackson.databind.*;
// 引入 IOException：文件内容流式读写与 IO 异常。
import java.io.IOException;
// 引入 *：集合、可选值及数据校验。
import java.util.*;
// 引入 *：HTTP 状态、头部和响应类型。
import org.springframework.http.*;
// 引入 PreAuthorize：Spring 接口或当前用户权限校验。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 MultiValueMap：MultiValueMap 提供的类型或方法支持。
import org.springframework.util.MultiValueMap;
// 引入 *：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.*;

// 注册返回 HTTP 响应的控制器。
@RestController
// 声明当前控制器的公共 URL 前缀。
@RequestMapping(value=ApiPaths.ADMIN+"/knowledge/uploads",produces=MediaType.APPLICATION_JSON_VALUE)
// 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
@PreAuthorize("hasAuthority('knowledge:manage')")
// 声明 @io.swagger.v3.oas.annotations.security.SecurityRequirement 注解所约定的框架绑定或校验行为。
@io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
// 限制上传清理的路径、查询与 JSON 输入，禁止客户端改写所有者或存储范围。
public class AdminKnowledgeUploadCleanupController {
    // 严格 JSON 读取器，拒绝重复键及根节点之后的多余内容。
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class).with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    // 声明或接收 service：当前接口依赖的业务服务。
    private final OwnedKnowledgeUploadCleanupService service;
    // 构造AdminKnowledgeUploadCleanupController，保存依赖或校验数据快照，供后续业务处理使用。
    public AdminKnowledgeUploadCleanupController(OwnedKnowledgeUploadCleanupService service){
        // 保存构造依赖：当前接口依赖的业务服务。
        this.service=service;
    }
    // 把 GET 路由绑定到当前只读入口。
    @GetMapping
    // 按已校验的范围和分页边界返回业务列表。
    public ResponseEntity<ApiResponse<Page>> list(@RequestParam MultiValueMap<String,String> query){
        // 根据上一页最后一条文件标识游标判断是否进入本分支（!Set.of("cursor","limit").containsAll(query.keySet())||query.values().stream().anyMatch(v -> v.size()!=1)）；条件触发则输入字段或业务规则校验失败的错误。
        if(!Set.of("cursor","limit").containsAll(query.keySet())||query.values().stream().anyMatch(v -> v.size()!=1))throw invalid();
        // 计算并保存 cursor（上一页最后一条文件标识游标）：query.containsKey("cursor")?id(query.getFirst("cursor")):null（查询条件、上一页最后一条文件标识游标、记录标识）。
        Long cursor=query.containsKey("cursor")?id(query.getFirst("cursor")):null;
        // 计算并保存 limit（本轮最多返回或领取的条数）：10。
        int limit=10;
        // 根据查询条件判断是否进入本分支（query.containsKey("limit"))）。
        if(query.containsKey("limit")){
            // 计算并保存 n（n）：id(query.getFirst("limit"))（记录标识、查询条件、本轮最多返回或领取的条数）。
            long n=id(query.getFirst("limit"));
            // 条件 n>20 决定当前分支；条件触发则输入字段或业务规则校验失败的错误。
            if(n>20)throw invalid();
            // 更新 limit（本轮最多返回或领取的条数）为(int)n。
            limit=(int)n;
        }
        // 返回按已校验的范围和分页边界返回业务列表。
        return ok(service.list(cursor,limit));
    }
    // 把 GET 路由绑定到当前只读入口。
    @GetMapping("/{fileId}")
    // 读取权限范围内的一条业务详情。
    public ResponseEntity<ApiResponse<View>> detail(@PathVariable String fileId,@RequestParam MultiValueMap<String,String> query){
        // 拒绝额外查询参数覆盖服务端确定的操作范围。
        noQuery(query);
        // 返回当前接口依赖的业务服务中的查询详情。
        return ok(service.detail(id(fileId)));
    }
    // 把 POST 路由绑定到当前写入或动作入口。
    @PostMapping(value="/{fileId}/cleanup",consumes=MediaType.APPLICATION_JSON_VALUE)
    // 声明 @io.swagger.v3.oas.annotations.Operation 注解所约定的框架绑定或校验行为。
    @io.swagger.v3.oas.annotations.Operation(summary="Explicitly clean one unregistered owned knowledge upload; repeats inspect the same durable intent",requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=CleanupRequest.class))))
    // 基于确认的文件指纹执行有租约和预算保护的上传清理。
    public ResponseEntity<ApiResponse<View>> cleanup(@PathVariable String fileId,@RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        // 拒绝额外查询参数覆盖服务端确定的操作范围。
        noQuery(query);
        // 计算并保存 value（待校验值）：id(fileId)（记录标识、文件标识）。
        long value=id(fileId);
        // 根据原始 JSON 请求体判断是否进入本分支（body==null||body.length()>2048）；条件触发则输入字段或业务规则校验失败的错误。
        if(body==null||body.length()>2048)throw invalid();
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try{
            // 计算并保存 input（输入数据或输入流）：JSON.readTree(body)（启用严格解析的 JSON 读取器、原始 JSON 请求体）。
            JsonNode input=JSON.readTree(body);
            // 核对用户确认的文件指纹，防止目标元数据已改变；条件触发则输入字段或业务规则校验失败的错误。
            if(input==null||!input.isObject()||input.size()!=2||!input.has("fingerprint")||!input.has("confirmation")||!input.path("fingerprint").isTextual()||!input.path("confirmation").isTextual())throw invalid();
            // 计算并保存 fingerprint（绑定文件身份和元数据的清理指纹）：输入数据或输入流中的本地文件路径。
            String fingerprint=input.path("fingerprint").textValue();
            // 核对用户确认的文件指纹，防止目标元数据已改变；条件触发则输入字段或业务规则校验失败的错误。
            if(!fingerprint.matches("[0-9a-f]{64}")||!"DELETE_UNREGISTERED_UPLOAD".equals(input.path("confirmation").textValue()))throw invalid();
            // 返回基于确认的文件指纹执行有租约和预算保护的上传清理。
            return ok(service.cleanup(value,fingerprint));
        }
        // 捕获流读取或临时文件 IO 失败，转换业务错误或记录清理日志。
        catch(IOException exception){
            // 输入字段或业务规则校验失败的错误。
            throw invalid();
        }
    }
    // 严格解析规范正整数标识，拒绝前导零和超界值。
    private long id(String text){
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try{
            // 根据提取的正文判断是否进入本分支（text==null||!text.matches("[1-9][0-9]）；条件触发则输入字段或业务规则校验失败的错误。
            if(text==null||!text.matches("[1-9][0-9]{0,18}"))throw invalid();
            // 返回Long.parseLong(text)（提取的正文）。
            return Long.parseLong(text);
        }
        // 把格式错误和数值溢出统一映射为参数校验失败。
        catch(NumberFormatException exception){
            // 输入字段或业务规则校验失败的错误。
            throw invalid();
        }
    }
    // 拒绝额外查询参数覆盖服务端确定的操作范围。
    private void noQuery(MultiValueMap<String,String> query){
        // 根据查询条件判断是否进入本分支（!query.isEmpty()）；条件触发则输入字段或业务规则校验失败的错误。
        if(!query.isEmpty())throw invalid();
    }
    // 封装成功响应并禁止客户端缓存。
    private <T>ResponseEntity<ApiResponse<T>> ok(T data){
        // 返回封装成功响应并禁止客户端缓存。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(data));
    }
    // 构造输入字段或业务规则校验失败的错误。
    private ApiException invalid(){
        // 参数格式或边界不符合接口约定。
        return new ApiException(ErrorCode.VALIDATION_FAILED,"Use canonical IDs, the documented query fields and the exact fingerprint and cleanup confirmation.");
    }
    // 声明 @io.swagger.v3.oas.annotations.media.Schema 注解所约定的框架绑定或校验行为。
    @io.swagger.v3.oas.annotations.media.Schema(name="OwnedKnowledgeUploadCleanupRequest",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,requiredProperties={"fingerprint","confirmation"})
    // CleanupRequest 的业务数据快照。
    public record CleanupRequest(@io.swagger.v3.oas.annotations.media.Schema(pattern="[0-9a-f]{64}")String fingerprint,@io.swagger.v3.oas.annotations.media.Schema(allowableValues={"DELETE_UNREGISTERED_UPLOAD"})String confirmation){
    }
}
