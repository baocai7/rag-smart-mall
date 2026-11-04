package com.example.smartmall.faq.api;

import com.example.smartmall.faq.application.FaqService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.ADMIN + "/cs/faqs")
@PreAuthorize("hasAuthority('faq:manage')")
public class AdminFaqController {

    private final FaqService service;
    private final CurrentPrincipalProvider principals;

    public AdminFaqController(FaqService service, CurrentPrincipalProvider principals) {
        this.service = service;
        this.principals = principals;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<FaqPageResponse>> list(
            @RequestParam(required = false) String productId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(FaqPageResponse.from(
                service.list(productId, status, page, size))));
    }

    @GetMapping("/{faqId}")
    public ResponseEntity<ApiResponse<FaqDetailResponse>> detail(@PathVariable String faqId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                FaqDetailResponse.from(service.detail(faqId))));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<FaqDetailResponse>> create(
            @RequestBody @Valid CreateFaqRequest request) {
        FaqDetailResponse response = FaqDetailResponse.from(service.create(
                request.productId(), request.title(), request.question(), request.answer(),
                request.effectiveFrom(), request.effectiveTo(), actor()));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{faqId}")
                .buildAndExpand(response.faq().id()).toUri();
        return ResponseEntity.created(location).cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(response));
    }

    @PostMapping("/{faqId}/versions")
    public ResponseEntity<ApiResponse<FaqDetailResponse>> createVersion(
            @PathVariable String faqId, @RequestBody @Valid FaqDraftRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                FaqDetailResponse.from(service.createDraftVersion(faqId, request.expectedFaqVersion(),
                        request.question(), request.answer(), request.effectiveFrom(),
                        request.effectiveTo(), actor()))));
    }

    @PutMapping("/{faqId}/versions/{versionId}")
    public ResponseEntity<ApiResponse<FaqDetailResponse>> updateDraft(
            @PathVariable String faqId, @PathVariable String versionId,
            @RequestBody @Valid FaqDraftRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                FaqDetailResponse.from(service.updateDraft(faqId, versionId, request.expectedFaqVersion(),
                        request.question(), request.answer(), request.effectiveFrom(),
                        request.effectiveTo(), actor()))));
    }

    @PostMapping("/{faqId}/versions/{versionId}/submit")
    public ResponseEntity<ApiResponse<FaqDetailResponse>> submit(
            @PathVariable String faqId, @PathVariable String versionId,
            @RequestBody @Valid FaqActionRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                FaqDetailResponse.from(service.submit(faqId, versionId, request.expectedFaqVersion(), actor()))));
    }

    @PostMapping("/{faqId}/versions/{versionId}/approve")
    public ResponseEntity<ApiResponse<FaqApprovalResponse>> approve(
            @PathVariable String faqId, @PathVariable String versionId,
            @RequestBody @Valid FaqActionRequest request) {
        return ResponseEntity.accepted().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                FaqApprovalResponse.from(service.approve(faqId, versionId, request.expectedFaqVersion(), actor()))));
    }

    private CurrentPrincipal actor() {
        return principals.current().orElseThrow(() ->
                new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."));
    }
}
