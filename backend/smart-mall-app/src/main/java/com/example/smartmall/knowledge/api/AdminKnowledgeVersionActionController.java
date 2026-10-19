package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.application.KnowledgeVersionPublicationService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(ApiPaths.ADMIN + "/knowledge/versions/{versionId}")
public class AdminKnowledgeVersionActionController {
    private final KnowledgeVersionPublicationService service;
    private final CurrentPrincipalProvider principals;

    public AdminKnowledgeVersionActionController(KnowledgeVersionPublicationService service,
            CurrentPrincipalProvider principals) {
        this.service = service;
        this.principals = principals;
    }

    @PostMapping("/publish")
    @PreAuthorize("hasAuthority('knowledge:manage')")
    public ResponseEntity<ApiResponse<KnowledgeVersionActionResponse>> publish(@PathVariable String versionId,
            @RequestBody @Valid KnowledgeVersionActionRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(KnowledgeVersionActionResponse.from(
                service.publish(id(versionId), request.expectedSourceVersion(), actor(), false))));
    }

    @PostMapping("/rollback")
    @PreAuthorize("hasAuthority('knowledge:manage')")
    public ResponseEntity<ApiResponse<KnowledgeVersionActionResponse>> rollback(@PathVariable String versionId,
            @RequestBody @Valid KnowledgeVersionActionRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(KnowledgeVersionActionResponse.from(
                service.publish(id(versionId), request.expectedSourceVersion(), actor(), true))));
    }

    @PostMapping("/disable")
    @PreAuthorize("hasAuthority('knowledge:manage')")
    public ResponseEntity<ApiResponse<KnowledgeVersionActionResponse>> disable(@PathVariable String versionId,
            @RequestBody @Valid KnowledgeVersionActionRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(KnowledgeVersionActionResponse.from(
                service.disable(id(versionId), request.expectedSourceVersion(), actor()))));
    }

    private long id(String value) {
        try {
            long id = Long.parseLong(value);
            if (id <= 0) throw new NumberFormatException();
            return id;
        } catch (NumberFormatException exception) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "versionId must be a positive integer within the supported ID range.");
        }
    }

    private CurrentPrincipal actor() {
        return principals.current().orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."));
    }
}
