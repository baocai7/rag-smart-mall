package com.example.smartmall.search.api;

import com.example.smartmall.search.application.ProductIndexCleanupService;
import com.example.smartmall.shared.api.*;
import com.example.smartmall.shared.error.*;
import java.util.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(value=ApiPaths.ADMIN+"/catalog/index-cleanup-candidates",produces=MediaType.APPLICATION_JSON_VALUE)
@PreAuthorize("hasAuthority('maintenance:manage')")
@io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
public class AdminProductIndexCleanupController {
    private final ProductIndexCleanupService service;
    public AdminProductIndexCleanupController(ProductIndexCleanupService service){this.service=service;}
    @io.swagger.v3.oas.annotations.Operation(summary="Review known product index task targets; this resource cannot delete an index")
    @io.swagger.v3.oas.annotations.Parameters({
        @io.swagger.v3.oas.annotations.Parameter(name="cursor",in=io.swagger.v3.oas.annotations.enums.ParameterIn.QUERY,schema=@io.swagger.v3.oas.annotations.media.Schema(type="string",pattern="[1-9][0-9]{0,18}")),
        @io.swagger.v3.oas.annotations.Parameter(name="limit",in=io.swagger.v3.oas.annotations.enums.ParameterIn.QUERY,schema=@io.swagger.v3.oas.annotations.media.Schema(type="integer",minimum="1",maximum="20",defaultValue="10"))})
    @GetMapping
    public ResponseEntity<ApiResponse<ProductIndexCleanupService.CleanupPage>> preview(@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query){
        if(!Set.of("cursor","limit").containsAll(query.keySet())||query.values().stream().anyMatch(v->v.size()!=1))throw invalid();
        Long cursor=query.containsKey("cursor")?id(query.getFirst("cursor")):null;int limit=10;
        if(query.containsKey("limit")){long n=id(query.getFirst("limit"));if(n>20)throw invalid();limit=(int)n;}
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.preview(cursor,limit)));
    }
    private long id(String value){try{if(value==null||!value.matches("[1-9][0-9]{0,18}"))throw invalid();return Long.parseLong(value);}catch(NumberFormatException e){throw invalid();}}
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid index cleanup preview query.");}
}
