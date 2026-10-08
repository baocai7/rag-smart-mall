package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.application.KnowledgeSourceQueryService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.ADMIN + "/knowledge/sources")
public class AdminKnowledgeSourceController {

    private final KnowledgeSourceQueryService service;

    public AdminKnowledgeSourceController(KnowledgeSourceQueryService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('knowledge:manage')")
    public ResponseEntity<ApiResponse<KnowledgeSourcePageResponse>> list(
            @RequestParam(required = false) String productId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ResponseEntity.ok(ApiResponse.ok(KnowledgeSourcePageResponse.from(
                service.list(productId, status, page, size))));
    }
}
