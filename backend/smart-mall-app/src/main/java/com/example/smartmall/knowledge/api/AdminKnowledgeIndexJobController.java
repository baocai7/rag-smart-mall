// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 KnowledgeIndexJobQueryService：规范化任务查询条件，基于当前权限提供分页、详情和带比较更新的人工重试。
import com.example.smartmall.knowledge.application.KnowledgeIndexJobQueryService;
// 引入 ApiPaths：统一 API 路径与响应包装。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse：统一 API 路径与响应包装。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 HttpStatus：HTTP 状态、头部和响应类型。
import org.springframework.http.HttpStatus;
// 引入 ResponseEntity：HTTP 状态、头部和响应类型。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize：Spring 接口或当前用户权限校验。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 GetMapping：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.GetMapping;
// 引入 PathVariable：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.PathVariable;
// 引入 PostMapping：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.PostMapping;
// 引入 RequestMapping：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入 RequestParam：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.RequestParam;
// 引入 RestController：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.RestController;

// 注册返回 HTTP 响应的控制器。
@RestController
// 声明当前控制器的公共 URL 前缀。
@RequestMapping(ApiPaths.ADMIN + "/knowledge/jobs")
// 提供知识索引任务分页、详情及人工重试 HTTP 入口。
public class AdminKnowledgeIndexJobController {

    // 声明或接收 service：当前接口依赖的业务服务。
    private final KnowledgeIndexJobQueryService service;

    // 构造AdminKnowledgeIndexJobController，保存依赖或校验数据快照，供后续业务处理使用。
    public AdminKnowledgeIndexJobController(KnowledgeIndexJobQueryService service) {
        // 保存构造依赖：当前接口依赖的业务服务。
        this.service = service;
    }

    // 把 GET 路由绑定到当前只读入口。
    @GetMapping
    // 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
    @PreAuthorize("hasAuthority('knowledge:manage')")
    // 按已校验的范围和分页边界返回业务列表。
    public ResponseEntity<ApiResponse<KnowledgeIndexJobPageResponse>> list(
            // 从查询参数绑定筛选或分页值。
            @RequestParam(required = false) String versionId,
            // 从查询参数绑定筛选或分页值。
            @RequestParam(required = false) String status,
            // 从查询参数绑定筛选或分页值。
            @RequestParam(required = false) String stage,
            // 从查询参数绑定筛选或分页值。
            @RequestParam(required = false) String page,
            // 从查询参数绑定筛选或分页值。
            @RequestParam(required = false) String size) {
        // 返回封装成功响应并禁止客户端缓存。
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(KnowledgeIndexJobPageResponse.from(
                // 按已校验的范围和分页边界返回业务列表。
                service.list(versionId, status, stage, page, size))));
    }

    // 把 GET 路由绑定到当前只读入口。
    @GetMapping("/{jobId}")
    // 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
    @PreAuthorize("hasAuthority('knowledge:manage')")
    // 读取权限范围内的一条业务详情。
    public ResponseEntity<ApiResponse<KnowledgeIndexJobResponse>> detail(
            // 从 URL 路径读取目标标识。
            @PathVariable String jobId) {
        // 返回封装成功响应并禁止客户端缓存。
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(
                // 传入KnowledgeIndexJobResponse的分页切片起始下标，供当前对象映射或边界校验使用。
                KnowledgeIndexJobResponse.from(service.detail(jobId))));
    }

    // 把 POST 路由绑定到当前写入或动作入口。
    @PostMapping("/{jobId}/retry")
    // 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
    @PreAuthorize("hasAuthority('knowledge:manage')")
    // 检查当前权限和失败任务预算后安排一次带审计的人工重试。
    public ResponseEntity<ApiResponse<KnowledgeIndexJobRetryResponse>> retry(
            // 从 URL 路径读取目标标识。
            @PathVariable String jobId) {
        // 返回ResponseEntity中的业务状态。
        return ResponseEntity.status(HttpStatus.ACCEPTED).header("Cache-Control", "no-store").body(ApiResponse.ok(
                // 传入KnowledgeIndexJobRetryResponse的分页切片起始下标，供当前对象映射或边界校验使用。
                KnowledgeIndexJobRetryResponse.from(service.retry(jobId))));
    }
}
