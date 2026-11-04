package com.example.smartmall.ai.api;

import com.example.smartmall.ai.application.PromptManagementService;
import com.example.smartmall.ai.domain.ModelProfile;
import com.example.smartmall.ai.domain.PromptTemplateSummary;
import com.example.smartmall.ai.domain.PromptVersion;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(ApiPaths.ADMIN + "/ai")
@PreAuthorize("hasAuthority('config:manage')")
public class AdminPromptManagementController {
    private final PromptManagementService service;
    private final CurrentPrincipalProvider principals;

    public AdminPromptManagementController(PromptManagementService service,
            CurrentPrincipalProvider principals) {
        this.service = service; this.principals = principals;
    }

    @GetMapping("/models")
    public ResponseEntity<ApiResponse<List<ModelResponse>>> models(
            @RequestParam(required = false) String capability,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(service.models(capability, status).stream()
                        .map(ModelResponse::from).toList()));
    }

    @GetMapping("/prompt-templates")
    public ResponseEntity<ApiResponse<List<TemplateResponse>>> templates(
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(service.templates(status).stream()
                        .map(TemplateResponse::from).toList()));
    }

    @GetMapping("/prompt-templates/{templateCode}/versions")
    public ResponseEntity<ApiResponse<List<VersionResponse>>> versions(
            @PathVariable String templateCode, @RequestParam(required = false) String status) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(service.versions(templateCode, status).stream()
                        .map(VersionResponse::from).toList()));
    }

    @PostMapping("/prompt-templates/{templateCode}/versions")
    public ResponseEntity<ApiResponse<VersionResponse>> createDraft(@PathVariable String templateCode,
            @Valid @RequestBody CreateVersionRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(VersionResponse.from(service.createDraft(
                        templateCode, request.content(), request.variablesSchema(), actor()))));
    }

    @PostMapping("/prompt-versions/{versionId}/activation")
    public ResponseEntity<ApiResponse<VersionResponse>> activate(@PathVariable String versionId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(VersionResponse.from(service.activate(versionId, actor()))));
    }

    private CurrentPrincipal actor() {
        return principals.current().orElseThrow(() -> new com.example.smartmall.shared.error.ApiException(
                com.example.smartmall.shared.error.ErrorCode.UNAUTHORIZED, "Authentication is required."));
    }

    public record CreateVersionRequest(@NotBlank @Size(max = 100_000) String content,
            @NotNull JsonNode variablesSchema) { }
    public record ModelResponse(String id, String profileCode, String provider, String capability,
            String modelName, String baseUrlConfigKey, Integer embeddingDims, Integer contextWindow,
            String optionsJson, String status, int version) {
        static ModelResponse from(ModelProfile p) { return new ModelResponse(Long.toUnsignedString(p.id()),
                p.profileCode(), p.provider(), p.capability(), p.modelName(), p.baseUrlConfigKey(),
                p.embeddingDims(), p.contextWindow(), p.optionsJson(), p.status(), p.version()); }
    }
    public record TemplateResponse(String id, String templateCode, String name, String purpose,
            String status, Integer activeVersionNo, String createdBy) {
        static TemplateResponse from(PromptTemplateSummary t) { return new TemplateResponse(
                Long.toUnsignedString(t.id()), t.templateCode(), t.name(), t.purpose(), t.status(),
                t.activeVersionNo(), Long.toUnsignedString(t.createdBy())); }
    }
    public record VersionResponse(String id, String templateCode, int versionNo, String content,
            String contentHash, JsonNode variablesSchema, String status, String createdBy,
            String approvedBy, LocalDateTime createdAt, LocalDateTime activatedAt) {
        static VersionResponse from(PromptVersion v) {
            JsonNode schema;
            try { schema = new com.fasterxml.jackson.databind.ObjectMapper().readTree(v.variablesSchema()); }
            catch (Exception ex) { schema = com.fasterxml.jackson.databind.node.NullNode.getInstance(); }
            return new VersionResponse(Long.toUnsignedString(v.id()), v.templateCode(), v.versionNo(),
                    v.content(), v.contentHash(), schema, v.status(), Long.toUnsignedString(v.createdBy()),
                    v.approvedBy() == null ? null : Long.toUnsignedString(v.approvedBy()), v.createdAt(), v.activatedAt());
        }
    }
}
