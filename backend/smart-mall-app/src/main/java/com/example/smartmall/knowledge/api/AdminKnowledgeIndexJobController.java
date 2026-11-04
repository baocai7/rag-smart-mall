package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.application.KnowledgeIndexJobQueryService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.ADMIN + "/knowledge/jobs")
public class AdminKnowledgeIndexJobController {

    private final KnowledgeIndexJobQueryService service;

    public AdminKnowledgeIndexJobController(KnowledgeIndexJobQueryService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('knowledge:manage')")
    public ResponseEntity<ApiResponse<KnowledgeIndexJobPageResponse>> list(
            @RequestParam(required = false) String versionId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String stage,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(KnowledgeIndexJobPageResponse.from(
                service.list(versionId, status, stage, page, size))));
    }

    @GetMapping("/{jobId}")
    @PreAuthorize("hasAuthority('knowledge:manage')")
    public ResponseEntity<ApiResponse<KnowledgeIndexJobResponse>> detail(
            @PathVariable String jobId) {
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(
                KnowledgeIndexJobResponse.from(service.detail(jobId))));
    }

    @PostMapping("/{jobId}/retry")
    @PreAuthorize("hasAuthority('knowledge:manage')")
    public ResponseEntity<ApiResponse<KnowledgeIndexJobRetryResponse>> retry(
            @PathVariable String jobId) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).header("Cache-Control", "no-store").body(ApiResponse.ok(
                KnowledgeIndexJobRetryResponse.from(service.retry(jobId))));
    }
}
