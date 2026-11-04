package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.application.KnowledgeVersionPublicationService;
import com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent.Operation;
import com.example.smartmall.shared.api.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(value=ApiPaths.ADMIN+"/knowledge/versions/{versionId}",produces=MediaType.APPLICATION_JSON_VALUE)
@PreAuthorize("hasAuthority('knowledge:manage')")
@io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
public class AdminKnowledgeVersionActionController {
    private final KnowledgeVersionPublicationService service;
    private final CurrentPrincipalProvider principals;
    public AdminKnowledgeVersionActionController(KnowledgeVersionPublicationService service,CurrentPrincipalProvider principals){this.service=service;this.principals=principals;}
    @PostMapping(value="/publish",consumes=MediaType.APPLICATION_JSON_VALUE)
    @io.swagger.v3.oas.annotations.Operation(summary="Confirm publication of one verified knowledge version",requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=KnowledgeVersionActionRequest.class))))
    public ResponseEntity<ApiResponse<KnowledgeVersionActionResponse>> publish(@PathVariable String versionId,@RequestParam MultiValueMap<String,String> query,@RequestBody String body){return apply(versionId,query,body,Operation.PUBLISH);}
    @PostMapping(value="/rollback",consumes=MediaType.APPLICATION_JSON_VALUE)
    @io.swagger.v3.oas.annotations.Operation(summary="Confirm rollback to one verified historical version with a reason",requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=KnowledgeVersionRollbackRequest.class))))
    public ResponseEntity<ApiResponse<KnowledgeVersionActionResponse>> rollback(@PathVariable String versionId,@RequestParam MultiValueMap<String,String> query,@RequestBody String body){return apply(versionId,query,body,Operation.ROLLBACK);}
    @PostMapping(value="/disable",consumes=MediaType.APPLICATION_JSON_VALUE)
    @io.swagger.v3.oas.annotations.Operation(summary="Confirm disabling the currently active knowledge version",requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=KnowledgeVersionActionRequest.class))))
    public ResponseEntity<ApiResponse<KnowledgeVersionActionResponse>> disable(@PathVariable String versionId,@RequestParam MultiValueMap<String,String> query,@RequestBody String body){return apply(versionId,query,body,Operation.DISABLE);}
    private ResponseEntity<ApiResponse<KnowledgeVersionActionResponse>> apply(String versionId,MultiValueMap<String,String> query,String body,Operation operation){
        if(!query.isEmpty())throw new ApiException(ErrorCode.VALIDATION_FAILED,"Knowledge version actions do not accept query overrides.");
        var consent=KnowledgeVersionActionInputs.parse(versionId,body,operation);
        var actor=principals.current().orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required."));
        var result=operation==Operation.DISABLE?service.disable(consent.versionId(),consent.expectedSourceVersion(),actor,consent)
                :service.publish(consent.versionId(),consent.expectedSourceVersion(),actor,operation==Operation.ROLLBACK,consent);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(KnowledgeVersionActionResponse.from(result)));
    }
}
