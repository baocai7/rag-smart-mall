package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.application.KnowledgeSourceQueryService;
import com.example.smartmall.knowledge.application.KnowledgeSourceWriteService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.ADMIN + "/knowledge/sources")
public class AdminKnowledgeSourceController {

    private final KnowledgeSourceQueryService service;
    private final KnowledgeSourceWriteService writeService;

    public AdminKnowledgeSourceController(KnowledgeSourceQueryService service,
            KnowledgeSourceWriteService writeService) {
        this.service = service;
        this.writeService = writeService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('knowledge:manage')")
    public ResponseEntity<ApiResponse<KnowledgeSourcePageResponse>> list(
            @RequestParam(required = false) String productId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(KnowledgeSourcePageResponse.from(
                service.list(productId, status, page, size))));
    }

    @GetMapping("/{sourceId}")
    @PreAuthorize("hasAuthority('knowledge:manage')")
    public ResponseEntity<ApiResponse<KnowledgeSourceResponse>> detail(@PathVariable String sourceId) {
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(KnowledgeSourceResponse.from(service.detail(sourceId))));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('knowledge:manage')")
    public ResponseEntity<ApiResponse<KnowledgeSourceResponse>> create(
            @Valid @RequestBody CreateKnowledgeSourceRequest request) {
        KnowledgeSourceResponse response = KnowledgeSourceResponse.from(writeService.create(
                request.sourceCode(), request.productId(), request.sourceType(),
                request.title(), request.description()));
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{sourceId}").buildAndExpand(response.id()).toUri();
        return ResponseEntity.created(location).header("Cache-Control", "no-store").body(ApiResponse.ok(response));
    }

    @PutMapping("/{sourceId}/product")
    @PreAuthorize("hasAuthority('knowledge:manage')")
    public ResponseEntity<ApiResponse<KnowledgeSourceResponse>> updateProduct(
            @PathVariable String sourceId,
            @Valid @RequestBody UpdateKnowledgeSourceProductRequest request) {
        long id = parseId(sourceId);
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(KnowledgeSourceResponse.from(
                writeService.updateProduct(id, request.productIdValue(), request.version()))));
    }

    @PatchMapping("/{sourceId}")
    @PreAuthorize("hasAuthority('knowledge:manage')")
    public ResponseEntity<ApiResponse<KnowledgeSourceResponse>> updateMetadata(
            @PathVariable String sourceId,
            @Valid @RequestBody UpdateKnowledgeSourceRequest request) {
        long id = parseId(sourceId);
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(KnowledgeSourceResponse.from(
                writeService.updateMetadata(id, request.sourceType(), request.title(),
                        request.descriptionValue(), request.version()))));
    }

    @PatchMapping("/{sourceId}/status")
    @PreAuthorize("hasAuthority('knowledge:manage')")
    public ResponseEntity<ApiResponse<KnowledgeSourceResponse>> updateStatus(
            @PathVariable String sourceId,
            @Valid @RequestBody UpdateKnowledgeSourceStatusRequest request) {
        long id = parseId(sourceId);
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(KnowledgeSourceResponse.from(
                writeService.updateStatus(id, request.status(), request.version()))));
    }
    private long parseId(String value) {
        try {
            long id=Long.parseUnsignedLong(value);
            if(id<=0)throw new NumberFormatException();
            return id;
        } catch(NumberFormatException exception) {
            throw new com.example.smartmall.shared.error.ApiException(
                    com.example.smartmall.shared.error.ErrorCode.VALIDATION_FAILED,
                    "sourceId must be a positive integer within the supported ID range.");
        }
    }
}
