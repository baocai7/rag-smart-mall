package com.example.smartmall.admin.api;

import com.example.smartmall.admin.application.AuditLogService;
import com.example.smartmall.admin.domain.AuditLogPage;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.CacheControl;
import org.springframework.core.io.InputStreamResource;
import org.springframework.web.bind.annotation.PatchMapping;

@RestController
@Validated
@RequestMapping(ApiPaths.ADMIN + "/platform/audit-logs")
public class AdminAuditController {
    private final AuditLogService service;
    private final CurrentPrincipalProvider principals;
    public AdminAuditController(AuditLogService service,CurrentPrincipalProvider principals){this.service=service;this.principals=principals;}

    @GetMapping
    @PreAuthorize("hasAuthority('audit:read')")
    public ResponseEntity<ApiResponse<AuditPageResponse>> list(
            @RequestParam(required=false) String actorUserId,@RequestParam(required=false) String actionCode,
            @RequestParam(required=false) String targetType,@RequestParam(required=false) String targetId,
            @RequestParam(required=false) String resultCode,@RequestParam(required=false) String traceId,
            @RequestParam(required=false) String from,@RequestParam(required=false) String to,
            @RequestParam(required=false) String cursor,@RequestParam(required=false) String limit){
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(AuditPageResponse.from(service.list(actorUserId,actionCode,targetType,targetId,resultCode,traceId,from,to,cursor,limit))));
    }

    @PostMapping("/export-requests")
    @PreAuthorize("hasAuthority('audit:read')")
    public ResponseEntity<ApiResponse<AuditLogService.ExportRequestResult>> requestExport(@Valid @RequestBody ExportRequest request,
            @RequestParam(required=false) String actorUserId,@RequestParam(required=false) String actionCode,
            @RequestParam(required=false) String targetType,@RequestParam(required=false) String targetId,
            @RequestParam(required=false) String resultCode,@RequestParam(required=false) String traceId,
            @RequestParam(required=false) String from,@RequestParam(required=false) String to){
        CurrentPrincipal actor=principals.current().orElseThrow(()->new IllegalStateException("Authenticated principal is unavailable"));
        return ResponseEntity.status(HttpStatus.ACCEPTED).cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(service.requestExport(actor.userId(),actor.roles(),request.reason(),request.confirmationText(),actorUserId,actionCode,targetType,targetId,resultCode,traceId,from,to)));
    }

    @GetMapping("/export-requests/{requestId}")
    @PreAuthorize("hasAuthority('audit:read')")
    public ResponseEntity<ApiResponse<ExportRequestResponse>> exportRequest(@org.springframework.web.bind.annotation.PathVariable String requestId) {
        var request = service.exportRequest(requestId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(new ExportRequestResponse(Long.toUnsignedString(request.id()),
                request.jobNo(),request.status(),request.progressPercent(),
                request.requestedBy()==null?null:Long.toUnsignedString(request.requestedBy()),
                request.resultFileId()==null?null:Long.toUnsignedString(request.resultFileId()),
                request.createdAt(),request.finishedAt())));
    }

    @PatchMapping("/export-requests/{requestId}/decision")
    @PreAuthorize("hasAuthority('audit:export')")
    public ResponseEntity<ApiResponse<AuditLogService.ExportDecisionResult>> decideExport(
            @org.springframework.web.bind.annotation.PathVariable String requestId,
            @Valid @RequestBody ExportDecision request) {
        CurrentPrincipal actor = principals.current().orElseThrow(
                () -> new IllegalStateException("Authenticated principal is unavailable"));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(service.decideExport(requestId, actor.userId(),
                request.approve(), request.reason())));
    }

    @org.springframework.web.bind.annotation.GetMapping("/export-requests/{requestId}/download")
    @PreAuthorize("hasAuthority('audit:export')")
    public ResponseEntity<InputStreamResource> downloadExport(
            @org.springframework.web.bind.annotation.PathVariable String requestId) {
        CurrentPrincipal actor = principals.current().orElseThrow(
                () -> new IllegalStateException("Authenticated principal is unavailable"));
        var download = service.downloadExport(requestId, actor.userId());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.contentType()))
                .contentLength(download.sizeBytes())
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + download.originalName().replace("\"", "") + "\"")
                .body(new InputStreamResource(download.stream()));
    }

    public record ExportRequest(@NotBlank @Size(min=20,max=500) String reason,
            @NotBlank String confirmationText){}
    public record ExportDecision(boolean approve, @Size(max=500) String reason) {}
    public record ExportRequestResponse(String id,String jobNo,String status,int progressPercent,
            String requestedBy,String resultFileId,LocalDateTime createdAt,LocalDateTime finishedAt){}
    public record AuditPageResponse(List<AuditEntryResponse> items,boolean hasMore,String nextCursor){
        static AuditPageResponse from(AuditLogPage p){return new AuditPageResponse(p.items().stream().map(AuditEntryResponse::from).toList(),p.hasMore(),p.nextCursor());}
    }
    public record AuditEntryResponse(String id,String traceId,String actorUserId,String actorRoleCode,String actionCode,String targetType,String targetId,String resultCode,String before,String after,LocalDateTime createdAt){
        static AuditEntryResponse from(com.example.smartmall.admin.domain.AuditLogEntry e){return new AuditEntryResponse(Long.toUnsignedString(e.id()),e.traceId(),e.actorUserId()==null?null:Long.toUnsignedString(e.actorUserId()),e.actorRoleCode(),e.actionCode(),e.targetType(),e.targetId(),e.resultCode(),e.beforeJson(),e.afterJson(),e.createdAt());}
    }
}
