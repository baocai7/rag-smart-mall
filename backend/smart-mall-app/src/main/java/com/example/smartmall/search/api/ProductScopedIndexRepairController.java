// 搜索模块HTTP接口与响应模型所在包。
package com.example.smartmall.search.api;

// 引入ProductRebuildService，用于管理全量重建与定点修复的预览、幂等申请、取消和发布申请。
import com.example.smartmall.search.application.ProductRebuildService;
// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.shared.api.*;
// 引入*，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.*;
// 引入JsonParser，解析、序列化或逐字段核验JSON数据。
import com.fasterxml.jackson.core.JsonParser;
// 引入*，解析、序列化或逐字段核验JSON数据。
import com.fasterxml.jackson.databind.*;
// 引入IOException，识别ES客户端传输失败。
import java.io.IOException;
// 引入*，提供集合、白名单、标识或基础数据工具。
import java.util.*;
// 引入*，构造HTTP状态、响应封装及缓存策略。
import org.springframework.http.*;
// 引入PreAuthorize，提供当前搜索实现需要的PreAuthorize类型契约。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入MultiValueMap，提供当前搜索实现需要的MultiValueMap类型契约。
import org.springframework.util.MultiValueMap;
// 引入*，声明HTTP路由、参数绑定或异常映射。
import org.springframework.web.bind.annotation.*;

// 注册JSON HTTP控制器，返回值由Spring序列化为响应体。
@RestController
// 限定本控制器的HTTP资源路径。
@RequestMapping(value=ApiPaths.ADMIN+"/catalog/products/{productId}/index-repairs",produces=MediaType.APPLICATION_JSON_VALUE)
// 声明入口的角色或权限要求，服务层仍按当前SQL事实复核授权。
@PreAuthorize("hasAuthority('catalog:manage') and hasAuthority('index-job:manage')")
// 在接口文档声明Bearer认证要求，实际授权仍由入口和服务层核验。
@io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
// 商品作用域内的修复HTTP入口，所有任务操作同时绑定商品ID与任务ID，防止访问其他商品的修复任务。
public class ProductScopedIndexRepairController {
    // 保存本用例固定规则JSON，避免调用方修改执行边界。
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class)
            // 严格拒绝JSON重复字段和尾随内容，避免同一确认字段出现不同解释。
            .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    // 保存当前HTTP用例应用服务，由当前对象后续步骤读取。
    private final ProductRebuildService service;
    // 注入ProductScopedIndexRepairController所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductScopedIndexRepairController(ProductRebuildService service){this.service=service;}

    // 把下方操作映射到声明的HTTP方法和路径。
    @GetMapping("/preview")
    // 读取当前权限、代际、模型与目录规模，返回绑定当前状态的操作预览。
    public ResponseEntity<ApiResponse<ProductRebuildService.RepairPreview>> preview(@PathVariable String productId,
            // 声明或传递query（单路搜索或管理端筛选条件），保持调用参数与当前业务范围一致。
            @io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query){
        // 拒绝此操作不支持的查询参数，避免默默忽略误传字段。
        noQuery(query);return response(HttpStatus.OK,service.previewScopedRepair(id(productId)));
    }
    // 向接口文档列出本入口允许的查询字段和格式，实际解析仍严格拒绝多余参数。
    @io.swagger.v3.oas.annotations.Parameters({
        // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
        @io.swagger.v3.oas.annotations.Parameter(name="cursor",in=io.swagger.v3.oas.annotations.enums.ParameterIn.QUERY,schema=@io.swagger.v3.oas.annotations.media.Schema(type="string",pattern="[1-9][0-9]{0,18}")),
        // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
        @io.swagger.v3.oas.annotations.Parameter(name="limit",in=io.swagger.v3.oas.annotations.enums.ParameterIn.QUERY,schema=@io.swagger.v3.oas.annotations.media.Schema(type="integer",minimum="1",maximum="20",defaultValue="10"))})
    // 把下方操作映射到声明的HTTP方法和路径。
    @GetMapping
    // 校验分页参数并查询当前权限范围内的任务或日志。
    public ResponseEntity<ApiResponse<ProductRebuildService.RebuildPage>> list(@PathVariable String productId,
            // 声明或传递query（单路搜索或管理端筛选条件），保持调用参数与当前业务范围一致。
            @io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query){
        // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
        if(!Set.of("cursor","limit").containsAll(query.keySet())||query.values().stream().anyMatch(v->v.size()!=1))throw invalid();
        // 计算并保存上一页末尾的标识游标，供当前步骤的后续校验或结果组装使用。
        Long cursor=query.containsKey("cursor")?id(query.getFirst("cursor")):null;
        // 计算并保存读取条数上限，供当前步骤的后续校验或结果组装使用。
        long limit=query.containsKey("limit")?id(query.getFirst("limit")):10;
        // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
        if(limit>20)throw invalid();
        // 返回本步骤结果：校验分页参数并查询当前权限范围内的任务或日志。
        return response(HttpStatus.OK,service.listRepairs(id(productId),cursor,(int)limit));
    }
    // 把下方操作映射到声明的HTTP方法和路径。
    @GetMapping("/{jobId}")
    // 在当前权限与命名空间范围内读取任务详情。
    public ResponseEntity<ApiResponse<ProductRebuildService.RebuildView>> detail(@PathVariable String productId,@PathVariable String jobId,
            // 声明或传递query（单路搜索或管理端筛选条件），保持调用参数与当前业务范围一致。
            @io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query){
        // 拒绝此操作不支持的查询参数，避免默默忽略误传字段。
        noQuery(query);return response(HttpStatus.OK,service.detailRepair(id(productId),id(jobId)));
    }
    // 说明本HTTP操作在接口文档中的用途。
    @io.swagger.v3.oas.annotations.Operation(requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,
            // 计算并保存知识正文，供当前步骤的后续校验或结果组装使用。
            content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=RepairRequest.class))))
    // 声明接口文档中的成功或错误响应。
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="202",description="Accepted repair of the product in this path; explicit repair publication remains required")
    // 把下方操作映射到声明的HTTP方法和路径。
    @PostMapping(consumes=MediaType.APPLICATION_JSON_VALUE)
    // 核验明确操作范围与幂等键，持久化经当前权限及预算检查后的任务申请。
    public ResponseEntity<ApiResponse<ProductRebuildService.RebuildView>> request(@PathVariable String productId,
            // 声明或传递query（单路搜索或管理端筛选条件），保持调用参数与当前业务范围一致。
            @io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        // 拒绝此操作不支持的查询参数，避免默默忽略误传字段。
        noQuery(query);
        // 取得product：只接受规范正十进制ID并校验long范围。
        long product=id(productId);
        // 取得跨模块或HTTP请求输入：严格解析JSON对象，拒绝重复键、未知字段、尾随内容和超大请求体。
        var input=object(body,Set.of("requestId","expectedActiveGeneration","expectedContractFingerprint","maxProducts","maxEmbeddingCalls","confirmation"));
        // 声明或传递value（待校验值），保持调用参数与当前业务范围一致。
        try{String value=text(input,"requestId");
            // 计算并保存索引实例UUID，供当前步骤的后续校验或结果组装使用。
            var uuid=UUID.fromString(value);
            // 核对目标仍是原授权UUID且未挂接受保护别名，避免同名索引重建后误操作新实例。
            if(!uuid.toString().equals(value))throw invalid();
            // 按当前已校验字段构造定点修复确认：模型预算只覆盖指定商品，交给调用方使用。
            return response(HttpStatus.ACCEPTED,service.requestScopedRepair(new ProductRepairCommand(uuid,product,integer(input,"expectedActiveGeneration"),
                    text(input,"expectedContractFingerprint"),integer(input,"maxProducts"),integer(input,"maxEmbeddingCalls"),text(input,"confirmation"))));
        // 将格式、范围或契约校验失败转换为此入口约定的安全错误。
        }catch(IllegalArgumentException e){throw invalid();}
    }
    // 说明本HTTP操作在接口文档中的用途。
    @io.swagger.v3.oas.annotations.Operation(requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,
            // 计算并保存知识正文，供当前步骤的后续校验或结果组装使用。
            content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=CancellationRequest.class))))
    // 把下方操作映射到声明的HTTP方法和路径。
    @PostMapping(value="/{jobId}/cancel",consumes=MediaType.APPLICATION_JSON_VALUE)
    // 要求任务尚可取消并保持明确授权范围，写入取消终态和审计。
    public ResponseEntity<ApiResponse<ProductRebuildService.RebuildView>> cancel(@PathVariable String productId,@PathVariable String jobId,
            // 声明或传递query（单路搜索或管理端筛选条件），保持调用参数与当前业务范围一致。
            @io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        // 拒绝此操作不支持的查询参数，避免默默忽略误传字段。
        noQuery(query);
        // 取得product：只接受规范正十进制ID并校验long范围。
        long product=id(productId),job=id(jobId);
        // 取得跨模块或HTTP请求输入：严格解析JSON对象，拒绝重复键、未知字段、尾随内容和超大请求体。
        var input=object(body,Set.of("confirmed"));
        // 核验跨模块或HTTP请求输入、二次确认后的别名绑定之间的约束，条件不满足时按当前分支拒绝或处理。
        if(!input.path("confirmed").isBoolean()||!input.path("confirmed").booleanValue())throw invalid();
        // 返回本步骤结果：要求任务尚可取消并保持明确授权范围，写入取消终态和审计。
        return response(HttpStatus.OK,service.cancelRepair(product,job));
    }
    // 说明本HTTP操作在接口文档中的用途。
    @io.swagger.v3.oas.annotations.Operation(requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,
            // 计算并保存知识正文，供当前步骤的后续校验或结果组装使用。
            content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=PublicationRequest.class))))
    // 声明接口文档中的成功或错误响应。
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="202",description="Publish only the confirmed repair task for this product")
    // 把下方操作映射到声明的HTTP方法和路径。
    @PostMapping(value="/{jobId}/publish",consumes=MediaType.APPLICATION_JSON_VALUE)
    // 严格解析用户确认的源代际、目标代际和契约，向服务层申请发布。
    public ResponseEntity<ApiResponse<ProductRebuildService.RebuildView>> publish(@PathVariable String productId,@PathVariable String jobId,
            // 声明或传递query（单路搜索或管理端筛选条件），保持调用参数与当前业务范围一致。
            @io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        // 拒绝此操作不支持的查询参数，避免默默忽略误传字段。
        noQuery(query);
        // 取得product：只接受规范正十进制ID并校验long范围。
        long product=id(productId),job=id(jobId);
        // 取得跨模块或HTTP请求输入：严格解析JSON对象，拒绝重复键、未知字段、尾随内容和超大请求体。
        var input=object(body,Set.of("sourceGeneration","targetGeneration","contractFingerprint","confirmation"));
        // 核验查询文本、跨模块或HTTP请求输入、显式操作确认词之间的约束，条件不满足时按当前分支拒绝或处理。
        if(!"PUBLISH_REPAIR".equals(text(input,"confirmation")))throw invalid();
        // 严格构造已确认的发布命令并交给服务层，格式或范围错误由本控制器映射为参数失败。
        try{return response(HttpStatus.ACCEPTED,service.requestRepairPublication(product,job,new ProductRebuildPublishCommand(
                // 解析字段为真正整数，或使用默认值解析公开搜索分页参数。
                integer(input,"sourceGeneration"),integer(input,"targetGeneration"),text(input,"contractFingerprint"),"PUBLISH")));
        // 将格式、范围或契约校验失败转换为此入口约定的安全错误。
        }catch(IllegalArgumentException e){throw invalid();}
    }
    // 严格解析JSON对象，拒绝重复键、未知字段、尾随内容和超大请求体。
    private JsonNode object(String body,Set<String> fields){
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if(body==null||body.length()>2048)throw invalid();
        // 传递每页条数，用于当前结果组装或下一步核验。
        try{var value=JSON.readTree(body);
            // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
            if(value==null||!value.isObject()||value.size()!=fields.size())throw invalid();
            // 建立实际读回字段值或文档去重集合，用于检测重复标识或分块序号。
            var actual=new HashSet<String>();value.fieldNames().forEachRemaining(actual::add);
            // 核验实际读回字段值或文档、索引字段mapping集合之间的约束，条件不满足时按当前分支拒绝或处理。
            if(!actual.equals(fields))throw invalid();
            // 返回待校验值。
            return value;
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        }catch(IOException e){throw invalid();}
    }
    // 声明或传递value（待校验值）、name（JSON字段名），保持调用参数与当前业务范围一致。
    private String text(JsonNode value,String name){var field=value.get(name);
        // 先区分缺失值与已提供值，仅对已提供的可选条件执行后续处理。
        if(field==null||!field.isTextual())throw invalid();return field.textValue();}
    // 解析字段为真正整数，或使用默认值解析公开搜索分页参数。
    private int integer(JsonNode value,String name){var field=value.get(name);
        // 先区分缺失值与已提供值，仅对已提供的可选条件执行后续处理。
        if(field==null||!field.isIntegralNumber()||!field.canConvertToInt())throw invalid();return field.intValue();}
    // 只接受规范正十进制ID并校验long范围。
    private long id(String value){try{if(value==null||!value.matches("[1-9][0-9]{0,18}"))throw invalid();
            // 声明或传递e（捕获到的内部异常），保持调用参数与当前业务范围一致。
            return Long.parseLong(value);}catch(NumberFormatException e){throw invalid();}}
    // 拒绝此操作不支持的查询参数，避免默默忽略误传字段。
    private void noQuery(MultiValueMap<String,String> query){if(!query.isEmpty())throw invalid();}
    // 将应用结果转换成公开响应并放入统一成功结构。
    private <T>ResponseEntity<ApiResponse<T>> response(HttpStatus status,T data){return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(ApiResponse.ok(data));}
    // 构造输入校验失败错误，拒绝不符合此入口约定的操作。
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid product-scoped repair confirmation or canonical identifier.");}
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductScopedIndexRepairRequest",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,
            requiredProperties={"requestId","expectedActiveGeneration","expectedContractFingerprint","maxProducts","maxEmbeddingCalls","confirmation"})
    // 接口输入模型，包含此操作需要明确确认的范围和字段；具体值由控制器严格解析。
    public record RepairRequest(UUID requestId,int expectedActiveGeneration,String expectedContractFingerprint,
            // 声明或传递maxProducts（确认的商品数量上限）、maxEmbeddingCalls（确认的模型调用上限），保持调用参数与当前业务范围一致。
            int maxProducts,@io.swagger.v3.oas.annotations.media.Schema(minimum="1",maximum="4")int maxEmbeddingCalls,
            // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
            @io.swagger.v3.oas.annotations.media.Schema(allowableValues={"REPAIR"})String confirmation) { }
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductScopedIndexRepairPublication",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,
            requiredProperties={"sourceGeneration","targetGeneration","contractFingerprint","confirmation"})
    // 接口输入模型，包含此操作需要明确确认的范围和字段；具体值由控制器严格解析。
    public record PublicationRequest(int sourceGeneration,int targetGeneration,String contractFingerprint,
            // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
            @io.swagger.v3.oas.annotations.media.Schema(allowableValues={"PUBLISH_REPAIR"})String confirmation) { }
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductScopedIndexRepairCancellation",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,requiredProperties={"confirmed"})
    // 接口输入模型，包含此操作需要明确确认的范围和字段；具体值由控制器严格解析。
    public record CancellationRequest(@io.swagger.v3.oas.annotations.media.Schema(allowableValues={"true"})boolean confirmed) { }
}
