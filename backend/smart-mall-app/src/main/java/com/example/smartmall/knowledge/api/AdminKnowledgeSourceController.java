// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 KnowledgeSourceQueryService：校验知识源筛选和分页条件，在查询前后核验当前知识管理权限。
import com.example.smartmall.knowledge.application.KnowledgeSourceQueryService;
// 引入 KnowledgeSourceWriteService：在乐观锁和当前管理权限保护下创建知识源、更新基础信息或启停，并记录前后快照审计。
import com.example.smartmall.knowledge.application.KnowledgeSourceWriteService;
// 引入 ApiPaths：统一 API 路径与响应包装。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse：统一 API 路径与响应包装。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 Valid：配置或请求字段的校验约束。
import jakarta.validation.Valid;
// 引入 ResponseEntity：HTTP 状态、头部和响应类型。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize：Spring 接口或当前用户权限校验。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 GetMapping：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.GetMapping;
// 引入 PostMapping：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.PostMapping;
// 引入 PathVariable：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.PathVariable;
// 引入 RequestBody：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.RequestBody;
// 引入 PutMapping：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.PutMapping;
// 引入 PatchMapping：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.PatchMapping;
// 引入 RequestMapping：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入 RequestParam：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.RequestParam;
// 引入 RestController：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.RestController;
// 引入 ServletUriComponentsBuilder：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

// 注册返回 HTTP 响应的控制器。
@RestController
// 声明当前控制器的公共 URL 前缀。
@RequestMapping(ApiPaths.ADMIN + "/knowledge/sources")
// 接收后台知识源列表、详情与创建更新请求，转换为知识源业务调用。
public class AdminKnowledgeSourceController {

    // 声明或接收 service：当前接口依赖的业务服务。
    private final KnowledgeSourceQueryService service;
    // 声明 writeService，承载当前方法或结果结构的对应业务数据。
    private final KnowledgeSourceWriteService writeService;

    // 构造AdminKnowledgeSourceController，保存依赖或校验数据快照，供后续业务处理使用。
    public AdminKnowledgeSourceController(KnowledgeSourceQueryService service,
            // 声明 writeService，承载当前方法或结果结构的对应业务数据。
            KnowledgeSourceWriteService writeService) {
        // 保存构造依赖：当前接口依赖的业务服务。
        this.service = service;
        // 保存构造依赖：writeService。
        this.writeService = writeService;
    }

    // 把 GET 路由绑定到当前只读入口。
    @GetMapping
    // 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
    @PreAuthorize("hasAuthority('knowledge:manage')")
    // 按已校验的范围和分页边界返回业务列表。
    public ResponseEntity<ApiResponse<KnowledgeSourcePageResponse>> list(
            // 从查询参数绑定筛选或分页值。
            @RequestParam(required = false) String productId,
            // 从查询参数绑定筛选或分页值。
            @RequestParam(required = false) String status,
            // 从查询参数绑定筛选或分页值。
            @RequestParam(required = false) String page,
            // 从查询参数绑定筛选或分页值。
            @RequestParam(required = false) String size) {
        // 返回封装成功响应并禁止客户端缓存。
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(KnowledgeSourcePageResponse.from(
                // 按已校验的范围和分页边界返回业务列表。
                service.list(productId, status, page, size))));
    }

    // 把 GET 路由绑定到当前只读入口。
    @GetMapping("/{sourceId}")
    // 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
    @PreAuthorize("hasAuthority('knowledge:manage')")
    // 读取权限范围内的一条业务详情。
    public ResponseEntity<ApiResponse<KnowledgeSourceResponse>> detail(@PathVariable String sourceId) {
        // 返回封装成功响应并禁止客户端缓存。
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(KnowledgeSourceResponse.from(service.detail(sourceId))));
    }

    // 把 POST 路由绑定到当前写入或动作入口。
    @PostMapping
    // 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
    @PreAuthorize("hasAuthority('knowledge:manage')")
    // 校验基础字段和当前权限后创建知识源并写审计。
    public ResponseEntity<ApiResponse<KnowledgeSourceResponse>> create(
            // 声明 @Valid @RequestBody CreateKnowledgeSourceRequest request) { 注解所约定的框架绑定或校验行为。
            @Valid @RequestBody CreateKnowledgeSourceRequest request) {
        // 计算并保存 response（response）：KnowledgeSourceResponse中的分页切片起始下标。
        KnowledgeSourceResponse response = KnowledgeSourceResponse.from(writeService.create(
                // 传入request的知识源业务编码，供当前对象映射或边界校验使用。
                request.sourceCode(), request.productId(), request.sourceType(),
                // 传入request的知识标题，供当前对象映射或边界校验使用。
                request.title(), request.description()));
        // 计算并保存 location（有时效的下载跳转地址）：ServletUriComponentsBuilder.fromCurrentRequest()。
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                // 传入response的记录标识，供当前对象映射或边界校验使用。
                .path("/{sourceId}").buildAndExpand(response.id()).toUri();
        // 返回ResponseEntity.created(location).header("Cache-Control", "no-store").body(ApiResponse.ok(response))（有时效的下载跳转地址、原始 JSON 请求体）。
        return ResponseEntity.created(location).header("Cache-Control", "no-store").body(ApiResponse.ok(response));
    }

    // 把 PUT 路由绑定到更新入口。
    @PutMapping("/{sourceId}/product")
    // 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
    @PreAuthorize("hasAuthority('knowledge:manage')")
    // 在尚未接收版本且乐观锁匹配时调整知识源商品绑定。
    public ResponseEntity<ApiResponse<KnowledgeSourceResponse>> updateProduct(
            // 从 URL 路径读取目标标识。
            @PathVariable String sourceId,
            // 声明 @Valid @RequestBody UpdateKnowledgeSourceProductRequest request) { 注解所约定的框架绑定或校验行为。
            @Valid @RequestBody UpdateKnowledgeSourceProductRequest request) {
        // 计算并保存 id（记录标识）：parseId(sourceId)（知识源标识）。
        long id = parseId(sourceId);
        // 返回封装成功响应并禁止客户端缓存。
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(KnowledgeSourceResponse.from(
                // 在尚未接收版本且乐观锁匹配时调整知识源商品绑定。
                writeService.updateProduct(id, request.productIdValue(), request.version()))));
    }

    // 把 PATCH 路由绑定到部分更新入口。
    @PatchMapping("/{sourceId}")
    // 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
    @PreAuthorize("hasAuthority('knowledge:manage')")
    // 仅在未接收内容版本时按乐观锁更新知识源类型、标题和说明。
    public ResponseEntity<ApiResponse<KnowledgeSourceResponse>> updateMetadata(
            // 从 URL 路径读取目标标识。
            @PathVariable String sourceId,
            // 声明 @Valid @RequestBody UpdateKnowledgeSourceRequest request) { 注解所约定的框架绑定或校验行为。
            @Valid @RequestBody UpdateKnowledgeSourceRequest request) {
        // 计算并保存 id（记录标识）：parseId(sourceId)（知识源标识）。
        long id = parseId(sourceId);
        // 返回封装成功响应并禁止客户端缓存。
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(KnowledgeSourceResponse.from(
                // 仅在未接收内容版本时按乐观锁更新知识源类型、标题和说明。
                writeService.updateMetadata(id, request.sourceType(), request.title(),
                        // 传入request的请求中的说明值，供当前对象映射或边界校验使用。
                        request.descriptionValue(), request.version()))));
    }

    // 把 PATCH 路由绑定到部分更新入口。
    @PatchMapping("/{sourceId}/status")
    // 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
    @PreAuthorize("hasAuthority('knowledge:manage')")
    // 按乐观锁启停知识源，停用时同时阻止未完成索引任务继续。
    public ResponseEntity<ApiResponse<KnowledgeSourceResponse>> updateStatus(
            // 从 URL 路径读取目标标识。
            @PathVariable String sourceId,
            // 声明 @Valid @RequestBody UpdateKnowledgeSourceStatusRequest request) { 注解所约定的框架绑定或校验行为。
            @Valid @RequestBody UpdateKnowledgeSourceStatusRequest request) {
        // 计算并保存 id（记录标识）：parseId(sourceId)（知识源标识）。
        long id = parseId(sourceId);
        // 返回封装成功响应并禁止客户端缓存。
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(KnowledgeSourceResponse.from(
                // 按乐观锁启停知识源，停用时同时阻止未完成索引任务继续。
                writeService.updateStatus(id, request.status(), request.version()))));
    }
    // 解析支持范围内的标识，拒绝格式错误或溢出。
    private long parseId(String value) {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 id（记录标识）：Long.parseUnsignedLong(value)（待校验值）。
            long id=Long.parseUnsignedLong(value);
            // 条件 id<=0 决定当前分支；条件触发则把格式、符号或数值溢出纳入标识校验失败处理。
            if(id<=0)throw new NumberFormatException();
            // 返回记录标识。
            return id;
        }
        // 把格式错误和数值溢出统一映射为参数校验失败。
        catch(NumberFormatException exception) {
            // 向上层传播本次失败，避免报告业务成功。
            throw new com.example.smartmall.shared.error.ApiException(
                    // 为当前构造或调用提供稳定失败分类。
                    com.example.smartmall.shared.error.ErrorCode.VALIDATION_FAILED,
                    "sourceId must be a positive integer within the supported ID range.");
        }
    }
}
