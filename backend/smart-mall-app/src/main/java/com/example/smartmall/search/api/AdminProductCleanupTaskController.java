// 搜索模块HTTP接口与响应模型所在包。
package com.example.smartmall.search.api;

// 引入ProductCleanupAdmissionService，用于承接管理员对具体物理索引及UUID的清理确认，重新检查候选指纹并创建或恢复清理任务。
import com.example.smartmall.search.application.ProductCleanupAdmissionService;
// 引入ProductCleanupReconciliationService，用于只观察索引当前身份并确认原授权UUID已不存在，将结果审计入库。
import com.example.smartmall.search.application.ProductCleanupReconciliationService;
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
@RequestMapping(value=ApiPaths.ADMIN+"/catalog/index-cleanups",produces=MediaType.APPLICATION_JSON_VALUE)
// 声明入口的角色或权限要求，服务层仍按当前SQL事实复核授权。
@PreAuthorize("hasAuthority('maintenance:manage')")
// 在接口文档声明Bearer认证要求，实际授权仍由入口和服务层核验。
@io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
// 管理端清理任务HTTP入口，严格限制请求字段和确认词，提供创建、查询、取消、重新授权及原UUID缺失对账。
public class AdminProductCleanupTaskController {
    // 严格拒绝JSON重复字段和尾随内容，避免同一确认字段出现不同解释。
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class).with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    // 保存当前HTTP用例应用服务，由当前对象后续步骤读取。
    private final ProductCleanupAdmissionService service;
    // 保存原UUID缺失对账服务，由当前对象后续步骤读取。
    private final ProductCleanupReconciliationService reconciliation;
    // 注入AdminProductCleanupTaskController所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public AdminProductCleanupTaskController(ProductCleanupAdmissionService service,ProductCleanupReconciliationService reconciliation){this.service=service;
        // 保存原UUID缺失对账服务，供该对象后续业务步骤使用。
        this.reconciliation=reconciliation;}
    // 向接口文档列出本入口允许的查询字段和格式，实际解析仍严格拒绝多余参数。
    @io.swagger.v3.oas.annotations.Parameters({
        // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
        @io.swagger.v3.oas.annotations.Parameter(name="cursor",in=io.swagger.v3.oas.annotations.enums.ParameterIn.QUERY,schema=@io.swagger.v3.oas.annotations.media.Schema(type="string",pattern="[1-9][0-9]{0,18}")),
        // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
        @io.swagger.v3.oas.annotations.Parameter(name="limit",in=io.swagger.v3.oas.annotations.enums.ParameterIn.QUERY,schema=@io.swagger.v3.oas.annotations.media.Schema(type="integer",minimum="1",maximum="20",defaultValue="10"))})
    // 把下方操作映射到声明的HTTP方法和路径。
    @GetMapping
    // 校验分页参数并查询当前权限范围内的任务或日志。
    public ResponseEntity<ApiResponse<ProductCleanupAdmissionService.TaskPage>> list(@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query){if(!Set.of("cursor","limit").containsAll(query.keySet())||query.values().stream().anyMatch(v->v.size()!=1))throw invalid();
        // 计算并保存上一页末尾的标识游标，供当前步骤的后续校验或结果组装使用。
        Long cursor=query.containsKey("cursor")?id(query.getFirst("cursor")):null;
        // 计算并保存读取条数上限，供当前步骤的后续校验或结果组装使用。
        int limit=10;
        // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
        if(query.containsKey("limit")){long n=id(query.getFirst("limit"));
            // 核验受影响行数或行映射序号之间的约束，条件不满足时按当前分支拒绝或处理。
            if(n>20)throw invalid();
            // 取得读取条数上限：统一包裹成功响应，并设置no-store禁止缓存管理操作结果。
            limit=(int)n;}return response(HttpStatus.OK,service.list(cursor,limit));}
    // 把下方操作映射到声明的HTTP方法和路径。
    @GetMapping("/{taskId}")
    // 在当前权限与命名空间范围内读取任务详情。
    public ResponseEntity<ApiResponse<ProductCleanupAdmissionService.TaskView>> detail(@PathVariable String taskId,@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query){noQuery(query);return response(HttpStatus.OK,service.detail(id(taskId)));}
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.Operation(requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=DeletionRequest.class))))
    // 声明接口文档中的成功或错误响应。
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="202",description="Accepted one exact confirmed index incarnation")
    // 把下方操作映射到声明的HTTP方法和路径。
    @PostMapping(consumes=MediaType.APPLICATION_JSON_VALUE)
    // 核验明确操作范围与幂等键，持久化经当前权限及预算检查后的任务申请。
    public ResponseEntity<ApiResponse<ProductCleanupAdmissionService.TaskView>> request(@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query,@RequestBody String body){noQuery(query);
        // 取得跨模块或HTTP请求输入：严格解析JSON对象，拒绝重复键、未知字段、尾随内容和超大请求体。
        var input=object(body,Set.of("requestId","sourceJobId","physicalIndex","indexUuid","candidateFingerprint","confirmation"));
        // 严格构造已确认的发布命令并交给服务层，格式或范围错误由本控制器映射为参数失败。
        try{String value=text(input,"requestId");
            // 计算并保存索引实例UUID，供当前步骤的后续校验或结果组装使用。
            var uuid=UUID.fromString(value);
            // 核对目标仍是原授权UUID且未挂接受保护别名，避免同名索引重建后误操作新实例。
            if(!uuid.toString().equals(value))throw invalid();
            // 按当前已校验字段构造管理员清理申请，交给调用方使用。
            return response(HttpStatus.ACCEPTED,service.request(new ProductCleanupCommand(uuid,id(text(input,"sourceJobId")),text(input,"physicalIndex"),text(input,"indexUuid"),text(input,"candidateFingerprint"),text(input,"confirmation"))));}catch(IllegalArgumentException e){throw invalid();}}
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.Operation(requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=CancellationRequest.class))))
    // 把下方操作映射到声明的HTTP方法和路径。
    @PostMapping(value="/{taskId}/cancel",consumes=MediaType.APPLICATION_JSON_VALUE)
    // 要求任务尚可取消并保持明确授权范围，写入取消终态和审计。
    public ResponseEntity<ApiResponse<ProductCleanupAdmissionService.TaskView>> cancel(@PathVariable String taskId,@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query,@RequestBody String body){noQuery(query);
        // 结束或取消尚未完成的异步/心跳任务，避免请求结束后继续占用资源。
        long id=id(taskId);
        // 结束或取消尚未完成的异步/心跳任务，避免请求结束后继续占用资源。
        var input=object(body,Set.of("confirmed"));
        // 只对已成功提交的异步任务执行取消，避免结束后仍占用检索资源。
        if(!input.path("confirmed").isBoolean()||!input.path("confirmed").asBoolean())throw invalid();
        // 结束或取消尚未完成的异步/心跳任务，避免请求结束后继续占用资源。
        return response(HttpStatus.OK,service.cancel(id));}
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.Operation(requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=ReauthorizationRequest.class))))
    // 声明接口文档中的成功或错误响应。
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="202",description="Reauthorize a review-required task after a fresh eligible preview")
    // 把下方操作映射到声明的HTTP方法和路径。
    @PostMapping(value="/{taskId}/resume",consumes=MediaType.APPLICATION_JSON_VALUE)
    // 在重新复核候选后更新授权者和预览指纹，重置本轮重试计数并重新排队。
    public ResponseEntity<ApiResponse<ProductCleanupAdmissionService.TaskView>> resume(@PathVariable String taskId,@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query,@RequestBody String body){noQuery(query);
        // 取得业务标识：只接受规范正十进制ID并校验long范围。
        long id=id(taskId);
        // 取得跨模块或HTTP请求输入：严格解析JSON对象，拒绝重复键、未知字段、尾随内容和超大请求体。
        var input=object(body,Set.of("physicalIndex","indexUuid","candidateFingerprint","confirmation"));
        // 严格构造已确认的发布命令并交给服务层，格式或范围错误由本控制器映射为参数失败。
        try{return response(HttpStatus.ACCEPTED,service.resume(id,new ProductCleanupResumeCommand(text(input,"physicalIndex"),text(input,"indexUuid"),text(input,"candidateFingerprint"),text(input,"confirmation"))));}catch(IllegalArgumentException e){throw invalid();}}
    // 把下方操作映射到声明的HTTP方法和路径。
    @GetMapping("/{taskId}/reconciliation-preview")
    // 返回原授权索引UUID是否仍存在的当前观察预览，此入口不删除索引。
    public ResponseEntity<ApiResponse<ProductCleanupReconciliationService.ReconciliationPreview>> reconciliationPreview(@PathVariable String taskId,@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query){noQuery(query);return response(HttpStatus.OK,reconciliation.preview(id(taskId)));}
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.Operation(summary="Confirm only that the originally authorized UUID is absent; this action never sends DELETE",requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=AbsenceConfirmation.class))))
    // 把下方操作映射到声明的HTTP方法和路径。
    @PostMapping(value="/{taskId}/reconcile",consumes=MediaType.APPLICATION_JSON_VALUE)
    // 以最新观察确认原UUID缺失，在SQL事务中结束清理任务并写入可重放审计。
    public ResponseEntity<ApiResponse<ProductCleanupAdmissionService.TaskView>> reconcile(@PathVariable String taskId,@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query,@RequestBody String body){noQuery(query);
        // 取得业务标识：只接受规范正十进制ID并校验long范围。
        long id=id(taskId);
        // 取得跨模块或HTTP请求输入：严格解析JSON对象，拒绝重复键、未知字段、尾随内容和超大请求体。
        var input=object(body,Set.of("physicalIndex","indexUuid","observedIndexUuid","observationFingerprint","confirmation"));
        // 严格构造已确认的发布命令并交给服务层，格式或范围错误由本控制器映射为参数失败。
        try{var current=input.get("observedIndexUuid");if(!current.isNull()&&!current.isTextual())throw invalid();
            // 按当前已校验字段构造对原授权索引UUID已不存在的明确确认，交给调用方使用。
            return response(HttpStatus.OK,reconciliation.confirm(id,new ProductCleanupAbsenceConfirmation(text(input,"physicalIndex"),text(input,"indexUuid"),current.isNull()?null:current.textValue(),text(input,"observationFingerprint"),text(input,"confirmation"))));}catch(IllegalArgumentException e){throw invalid();}}
    // 严格解析JSON对象，拒绝重复键、未知字段、尾随内容和超大请求体。
    private JsonNode object(String body,Set<String> fields){
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if(body==null||body.length()>2048)throw invalid();
        // 声明或传递value（待校验值），保持调用参数与当前业务范围一致。
        try{JsonNode value=JSON.readTree(body);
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
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid cleanup request; use the documented fields, canonical identifiers and explicit confirmation.");}
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexDeletionRequest",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,requiredProperties={"requestId","sourceJobId","physicalIndex","indexUuid","candidateFingerprint","confirmation"})
    // 接口输入模型，包含此操作需要明确确认的范围和字段；具体值由控制器严格解析。
    public record DeletionRequest(UUID requestId,String sourceJobId,String physicalIndex,String indexUuid,String candidateFingerprint,@io.swagger.v3.oas.annotations.media.Schema(allowableValues={"DELETE_INDEX"})String confirmation) { }
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexDeletionCancellation",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,requiredProperties={"confirmed"})
    // 接口输入模型，包含此操作需要明确确认的范围和字段；具体值由控制器严格解析。
    public record CancellationRequest(@io.swagger.v3.oas.annotations.media.Schema(allowableValues={"true"})boolean confirmed) { }
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexDeletionReauthorization",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,requiredProperties={"physicalIndex","indexUuid","candidateFingerprint","confirmation"})
    // 接口输入模型，包含此操作需要明确确认的范围和字段；具体值由控制器严格解析。
    public record ReauthorizationRequest(String physicalIndex,String indexUuid,String candidateFingerprint,@io.swagger.v3.oas.annotations.media.Schema(allowableValues={"DELETE_INDEX"})String confirmation) { }    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexCleanupAbsenceConfirmation",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,requiredProperties={"physicalIndex","indexUuid","observedIndexUuid","observationFingerprint","confirmation"})
    // 接口输入模型，包含此操作需要明确确认的范围和字段；具体值由控制器严格解析。
    public record AbsenceConfirmation(String physicalIndex,String indexUuid,@io.swagger.v3.oas.annotations.media.Schema(nullable=true)String observedIndexUuid,String observationFingerprint,@io.swagger.v3.oas.annotations.media.Schema(allowableValues={"CONFIRM_ORIGINAL_ABSENT"})String confirmation) { }

}
