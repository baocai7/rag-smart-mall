package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.application.KnowledgeVersionActionReceiptService;
import com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent.Operation;
import com.example.smartmall.shared.api.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(value = ApiPaths.ADMIN + "/knowledge/versions/{versionId}", produces = MediaType.APPLICATION_JSON_VALUE)
@PreAuthorize("hasAuthority('knowledge:manage')")
@io.swagger.v3.oas.annotations.security.SecurityRequirement(name = "bearerAuth")
public class AdminKnowledgeVersionActionReceiptController {
    private final KnowledgeVersionActionReceiptService service;
    private final CurrentPrincipalProvider principals;
    public AdminKnowledgeVersionActionReceiptController(KnowledgeVersionActionReceiptService service, CurrentPrincipalProvider principals) {
        this.service = service;
        this.principals = principals;
    }

    @PostMapping(value = "/{operation}/result", consumes = MediaType.APPLICATION_JSON_VALUE)
    @io.swagger.v3.oas.annotations.Operation(summary = "Verify this actor's original confirmed knowledge action without executing it",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @io.swagger.v3.oas.annotations.media.Content(schema = @io.swagger.v3.oas.annotations.media.Schema(
                            oneOf = {KnowledgeVersionActionRequest.class, KnowledgeVersionRollbackRequest.class}))))
    public ResponseEntity<ApiResponse<KnowledgeVersionActionObservationResponse>> observe(@PathVariable String versionId,
            @PathVariable @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(allowableValues = {"publish", "rollback", "disable"})) String operation,
            @RequestParam MultiValueMap<String, String> query, @RequestBody String body) {
        if (!query.isEmpty()) throw invalid();
        Operation action = switch (operation) {
            case "publish" -> Operation.PUBLISH;
            case "rollback" -> Operation.ROLLBACK;
            case "disable" -> Operation.DISABLE;
            default -> throw invalid();
        };
        var consent = KnowledgeVersionActionInputs.parse(versionId, body, action);
        var actor = principals.current().orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                ApiResponse.ok(KnowledgeVersionActionObservationResponse.from(service.observe(actor, consent))));
    }
    private ApiException invalid() {
        return new ApiException(ErrorCode.VALIDATION_FAILED, "Use a documented action and its original confirmed payload without query overrides.");
    }
}
