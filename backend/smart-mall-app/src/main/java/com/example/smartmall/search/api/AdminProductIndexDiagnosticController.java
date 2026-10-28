package com.example.smartmall.search.api;

import com.example.smartmall.search.application.ProductIndexDiagnosticService;
import com.example.smartmall.shared.api.*;
import com.example.smartmall.shared.error.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(value=ApiPaths.ADMIN+"/catalog/products/{productId}/index-diagnostic",produces=MediaType.APPLICATION_JSON_VALUE)
@PreAuthorize("hasAuthority('catalog:manage') and hasAuthority('index-job:manage')")
@io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
public class AdminProductIndexDiagnosticController {
    private final ProductIndexDiagnosticService service;
    public AdminProductIndexDiagnosticController(ProductIndexDiagnosticService service) { this.service=service; }

    @GetMapping
    public ResponseEntity<ApiResponse<ProductIndexDiagnosticService.Diagnostic>> read(@PathVariable String productId,
            @io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query) {
        if(!query.isEmpty())throw invalid();
        final long id;
        try {
            if(productId==null||!productId.matches("[1-9][0-9]{0,18}"))throw invalid();
            id=Long.parseLong(productId);
        } catch(NumberFormatException e) { throw invalid(); }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.read(id)));
    }
    private ApiException invalid() { return new ApiException(ErrorCode.VALIDATION_FAILED,"Use one canonical product ID without query parameters."); }
}
