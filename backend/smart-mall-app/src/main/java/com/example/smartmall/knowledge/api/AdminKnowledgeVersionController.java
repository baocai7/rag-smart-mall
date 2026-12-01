// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 KnowledgeVersionQueryService：校验知识源、版本状态及分页边界，查询版本列表后再次核验当前权限。
import com.example.smartmall.knowledge.application.KnowledgeVersionQueryService;
// 引入 KnowledgeChunkPreviewService：读取并校验版本原文，按页返回有限分块预览；需人工复核的文档不暴露片段正文。
import com.example.smartmall.knowledge.application.KnowledgeChunkPreviewService;
// 引入 ApiPaths：统一 API 路径与响应包装。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse：统一 API 路径与响应包装。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 ResponseEntity：HTTP 状态、头部和响应类型。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize：Spring 接口或当前用户权限校验。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 GetMapping：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.GetMapping;
// 引入 PathVariable：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.PathVariable;
// 引入 RequestMapping：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入 RequestParam：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.RequestParam;
// 引入 RestController：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.RestController;

// 注册返回 HTTP 响应的控制器。
@RestController
// 声明当前控制器的公共 URL 前缀。
@RequestMapping(ApiPaths.ADMIN + "/knowledge/versions")
// 接收版本列表与分块预览请求。
public class AdminKnowledgeVersionController {

    // 声明或接收 service：当前接口依赖的业务服务。
    private final KnowledgeVersionQueryService service;
    // 声明 chunkPreviewService，承载当前方法或结果结构的对应业务数据。
    private final KnowledgeChunkPreviewService chunkPreviewService;

    // 构造AdminKnowledgeVersionController，保存依赖或校验数据快照，供后续业务处理使用。
    public AdminKnowledgeVersionController(KnowledgeVersionQueryService service,
            // 声明 chunkPreviewService，承载当前方法或结果结构的对应业务数据。
            KnowledgeChunkPreviewService chunkPreviewService) {
        // 保存构造依赖：当前接口依赖的业务服务。
        this.service = service;
        // 保存构造依赖：chunkPreviewService。
        this.chunkPreviewService = chunkPreviewService;
    }

    // 把 GET 路由绑定到当前只读入口。
    @GetMapping
    // 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
    @PreAuthorize("hasAuthority('knowledge:manage')")
    // 按已校验的范围和分页边界返回业务列表。
    public ResponseEntity<ApiResponse<KnowledgeVersionPageResponse>> list(
            // 从查询参数绑定筛选或分页值。
            @RequestParam String sourceId,
            // 从查询参数绑定筛选或分页值。
            @RequestParam(required = false) String status,
            // 从查询参数绑定筛选或分页值。
            @RequestParam(required = false) String page,
            // 从查询参数绑定筛选或分页值。
            @RequestParam(required = false) String size) {
        // 返回封装成功响应并禁止客户端缓存。
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(KnowledgeVersionPageResponse.from(
                // 按已校验的范围和分页边界返回业务列表。
                service.list(sourceId, status, page, size))));
    }

    // 把 GET 路由绑定到当前只读入口。
    @GetMapping("/{versionId}/chunks/preview")
    // 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
    @PreAuthorize("hasAuthority('knowledge:manage')")
    // 把知识版本分块预览请求交给业务服务。
    public ResponseEntity<ApiResponse<KnowledgeChunkPreviewService.KnowledgeChunkPreview>> previewChunks(
            // 从 URL 路径读取目标标识。
            @PathVariable String versionId,
            // 从查询参数绑定筛选或分页值。
            @RequestParam(required = false) String page,
            // 从查询参数绑定筛选或分页值。
            @RequestParam(required = false) String size) {
        // 返回封装成功响应并禁止客户端缓存。
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(chunkPreviewService.preview(versionId, page, size)));
    }
}
