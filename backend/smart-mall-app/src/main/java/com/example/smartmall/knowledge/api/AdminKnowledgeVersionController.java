package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.application.KnowledgeVersionQueryService;
import com.example.smartmall.knowledge.application.KnowledgeChunkPreviewService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.ADMIN + "/knowledge/versions")
public class AdminKnowledgeVersionController {

    private final KnowledgeVersionQueryService service;
    private final KnowledgeChunkPreviewService chunkPreviewService;

    public AdminKnowledgeVersionController(KnowledgeVersionQueryService service,
            KnowledgeChunkPreviewService chunkPreviewService) {
        this.service = service;
        this.chunkPreviewService = chunkPreviewService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('knowledge:manage')")
    public ResponseEntity<ApiResponse<KnowledgeVersionPageResponse>> list(
            @RequestParam String sourceId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(KnowledgeVersionPageResponse.from(
                service.list(sourceId, status, page, size))));
    }

    @GetMapping("/{versionId}/chunks/preview")
    @PreAuthorize("hasAuthority('knowledge:manage')")
    public ResponseEntity<ApiResponse<KnowledgeChunkPreviewService.KnowledgeChunkPreview>> previewChunks(
            @PathVariable String versionId,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(chunkPreviewService.preview(versionId, page, size)));
    }
}
