// 声明Audit所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.api;

// 引入 AuditLogService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.AuditLogService;
// 引入 AuditLogPage：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditLogPage;
// 引入 ApiPaths：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 Valid：声明输入字段和请求的校验约束。
import jakarta.validation.Valid;
// 引入 NotBlank：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.NotBlank;
// 引入 Size：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.Size;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 HttpStatus：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.HttpStatus;
// 引入 ResponseEntity：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 Validated，用于本文件的类型声明与实现依赖。
import org.springframework.validation.annotation.Validated;
// 引入 GetMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.GetMapping;
// 引入 PostMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.PostMapping;
// 引入 RequestBody：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RequestBody;
// 引入 RequestMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入 RequestParam：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RequestParam;
// 引入 RestController：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RestController;
// 引入 HttpHeaders：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.HttpHeaders;
// 引入 MediaType：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.MediaType;
// 引入 CacheControl：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.CacheControl;
// 引入 InputStreamResource，用于本文件的类型声明与实现依赖。
import org.springframework.core.io.InputStreamResource;
// 引入 PatchMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.PatchMapping;

// 注册 REST 控制器，由 Spring 将返回对象序列化为 HTTP 响应。
@RestController
// 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
@Validated
// 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
@RequestMapping(ApiPaths.ADMIN + "/platform/audit-logs")
// Audit：接收 HTTP 参数，调用应用服务并构造响应。
public class AdminAuditController {
    // 声明审计日志应用服务依赖，由构造器注入后供业务使用。
    private final AuditLogService service;
    // 声明当前请求身份提供器依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider principals;
    // 通过构造器接收Audit所需依赖，并保存供后续业务调用。
    public AdminAuditController(AuditLogService service,CurrentPrincipalProvider principals){this.service=service;this.principals=principals;}

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @GetMapping
    // 进入接口前由 Spring Security 校验这里声明的访问权限。
    @PreAuthorize("hasAuthority('audit:read')")
    // 读取Audit列表。
    public ResponseEntity<ApiResponse<AuditPageResponse>> list(
            // 从请求体、查询串或路径绑定下方接口参数。
            @RequestParam(required=false) String actorUserId,@RequestParam(required=false) String actionCode,
            // 从请求体、查询串或路径绑定下方接口参数。
            @RequestParam(required=false) String targetType,@RequestParam(required=false) String targetId,
            // 从请求体、查询串或路径绑定下方接口参数。
            @RequestParam(required=false) String resultCode,@RequestParam(required=false) String traceId,
            // 从请求体、查询串或路径绑定下方接口参数。
            @RequestParam(required=false) String from,@RequestParam(required=false) String to,
            // 从请求体、查询串或路径绑定下方接口参数。
            @RequestParam(required=false) String cursor,@RequestParam(required=false) String limit){
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                // 读取Audit列表。
                .body(ApiResponse.ok(AuditPageResponse.from(service.list(actorUserId,actionCode,targetType,targetId,resultCode,traceId,from,to,cursor,limit))));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PostMapping("/export-requests")
    // 进入接口前由 Spring Security 校验这里声明的访问权限。
    @PreAuthorize("hasAuthority('audit:read')")
    // 校验导出理由、确认语及范围，写入待审核导出申请。
    public ResponseEntity<ApiResponse<AuditLogService.ExportRequestResult>> requestExport(@Valid @RequestBody ExportRequest request,
            // 从请求体、查询串或路径绑定下方接口参数。
            @RequestParam(required=false) String actorUserId,@RequestParam(required=false) String actionCode,
            // 从请求体、查询串或路径绑定下方接口参数。
            @RequestParam(required=false) String targetType,@RequestParam(required=false) String targetId,
            // 从请求体、查询串或路径绑定下方接口参数。
            @RequestParam(required=false) String resultCode,@RequestParam(required=false) String traceId,
            // 从请求体、查询串或路径绑定下方接口参数。
            @RequestParam(required=false) String from,@RequestParam(required=false) String to){
        // 取得当前请求的有效认证主体，保存为操作者认证主体供后续使用。
        CurrentPrincipal actor=principals.current().orElseThrow(()->new IllegalStateException("Authenticated principal is unavailable"));
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.status(HttpStatus.ACCEPTED).cacheControl(CacheControl.noStore())
                // 校验导出理由、确认语及范围，写入待审核导出申请。
                .body(ApiResponse.ok(service.requestExport(actor.userId(),actor.roles(),request.reason(),request.confirmationText(),actorUserId,actionCode,targetType,targetId,resultCode,traceId,from,to)));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @GetMapping("/export-requests/{requestId}")
    // 进入接口前由 Spring Security 校验这里声明的访问权限。
    @PreAuthorize("hasAuthority('audit:read')")
    // 读取导出申请状态并在返回前复核实时权限。
    public ResponseEntity<ApiResponse<ExportRequestResponse>> exportRequest(@org.springframework.web.bind.annotation.PathVariable String requestId) {
        // 取得读取导出申请状态并在返回前复核实时权限的结果，保存为Export请求 DTO供后续使用。
        var request = service.exportRequest(requestId);
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                // 将业务结果封装到统一响应体。
                .body(ApiResponse.ok(new ExportRequestResponse(Long.toUnsignedString(request.id()),
                // 传入Export请求 DTO中的导出任务业务编号、Export请求 DTO中的状态编码、Export请求 DTO中的任务进度百分比，按上方方法或记录构造器的参数顺序绑定。
                request.jobNo(),request.status(),request.progressPercent(),
                // 传入根据Export请求 DTO经 requestedBy 处理得到的业务值选择空值或ID 的无符号十进制文本，避免前端数字精度丢失，对应上方调用或结果构造中的参数。
                request.requestedBy()==null?null:Long.toUnsignedString(request.requestedBy()),
                // 传入根据Export请求 DTO经 resultFileId 处理得到的业务值选择空值或ID 的无符号十进制文本，避免前端数字精度丢失，对应上方调用或结果构造中的参数。
                request.resultFileId()==null?null:Long.toUnsignedString(request.resultFileId()),
                // 传入Export请求 DTO中的记录创建时间、Export请求 DTO中的任务结束时间，按上方方法或记录构造器的参数顺序绑定。
                request.createdAt(),request.finishedAt())));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PatchMapping("/export-requests/{requestId}/decision")
    // 进入接口前由 Spring Security 校验这里声明的访问权限。
    @PreAuthorize("hasAuthority('audit:export')")
    // 禁止申请人自审，并以条件更新写入审批决定和审计记录。
    public ResponseEntity<ApiResponse<AuditLogService.ExportDecisionResult>> decideExport(
            // 从请求体、查询串或路径绑定下方接口参数。
            @org.springframework.web.bind.annotation.PathVariable String requestId,
            // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
            @Valid @RequestBody ExportDecision request) {
        // 取得当前请求的有效认证主体，保存为操作者认证主体供后续使用。
        CurrentPrincipal actor = principals.current().orElseThrow(
                // 传入IllegalStateException 异常对象，对应上方调用或结果构造中的参数。
                () -> new IllegalStateException("Authenticated principal is unavailable"));
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                // 禁止申请人自审，并以条件更新写入审批决定和审计记录。
                .body(ApiResponse.ok(service.decideExport(requestId, actor.userId(),
                // 传入接口请求数据中的是否审核通过、接口请求数据中的申请或审批原因，按上方方法或记录构造器的参数顺序绑定。
                request.approve(), request.reason())));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @org.springframework.web.bind.annotation.GetMapping("/export-requests/{requestId}/download")
    // 进入接口前由 Spring Security 校验这里声明的访问权限。
    @PreAuthorize("hasAuthority('audit:export')")
    // 取得可下载文件流，原子标记已下载，并在返回前复核导出权限。
    public ResponseEntity<InputStreamResource> downloadExport(
            // 从请求体、查询串或路径绑定下方接口参数。
            @org.springframework.web.bind.annotation.PathVariable String requestId) {
        // 取得当前请求的有效认证主体，保存为操作者认证主体供后续使用。
        CurrentPrincipal actor = principals.current().orElseThrow(
                // 传入IllegalStateException 异常对象，对应上方调用或结果构造中的参数。
                () -> new IllegalStateException("Authenticated principal is unavailable"));
        // 取得取得可下载文件流，原子标记已下载，并在返回前复核导出权限的结果，保存为可下载文件描述供后续使用。
        var download = service.downloadExport(requestId, actor.userId());
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok()
                // 声明响应内容类型。
                .contentType(MediaType.parseMediaType(download.contentType()))
                // 声明下载响应的字节长度。
                .contentLength(download.sizeBytes())
                // 设置禁止存储等响应缓存策略。
                .cacheControl(CacheControl.noStore())
                // 写入响应头。
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                        "attachment; filename=\"" + download.originalName().replace("\"", "") + "\"")
                // 将业务结果封装到统一响应体。
                .body(new InputStreamResource(download.stream()));
    }

    // 以不可变记录承载Audit的 ExportRequest，供层间传递或形成快照。
    public record ExportRequest(@NotBlank @Size(min=20,max=500) String reason,
            // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
            @NotBlank String confirmationText){}
    // 以不可变记录承载Audit的 ExportDecision，供层间传递或形成快照。
    public record ExportDecision(boolean approve, @Size(max=500) String reason) {}
    // 以不可变记录承载Audit的 ExportRequestResponse，供层间传递或形成快照。
    public record ExportRequestResponse(String id,String jobNo,String status,int progressPercent,
            // 接收申请人 ID、导出结果文件 ID、记录创建时间、任务结束时间，供本方法或记录组件使用。
            String requestedBy,String resultFileId,LocalDateTime createdAt,LocalDateTime finishedAt){}
    // 以不可变记录承载Audit的 AuditPageResponse，供层间传递或形成快照。
    public record AuditPageResponse(List<AuditEntryResponse> items,boolean hasMore,String nextCursor){
        // 将业务层对象映射为接口响应。
        static AuditPageResponse from(AuditLogPage p){return new AuditPageResponse(p.items().stream().map(AuditEntryResponse::from).toList(),p.hasMore(),p.nextCursor());}
    }
    // 以不可变记录承载Audit的 AuditEntryResponse，供层间传递或形成快照。
    public record AuditEntryResponse(String id,String traceId,String actorUserId,String actorRoleCode,String actionCode,String targetType,String targetId,String resultCode,String before,String after,LocalDateTime createdAt){
        // 将业务层对象映射为接口响应。
        static AuditEntryResponse from(com.example.smartmall.admin.domain.AuditLogEntry e){return new AuditEntryResponse(Long.toUnsignedString(e.id()),e.traceId(),e.actorUserId()==null?null:Long.toUnsignedString(e.actorUserId()),e.actorRoleCode(),e.actionCode(),e.targetType(),e.targetId(),e.resultCode(),e.beforeJson(),e.afterJson(),e.createdAt());}
    }
}
