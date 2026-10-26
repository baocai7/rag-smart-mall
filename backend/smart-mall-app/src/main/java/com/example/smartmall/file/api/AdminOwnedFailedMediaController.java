package com.example.smartmall.file.api;

import com.example.smartmall.file.application.OwnedFailedMediaQueryService;
import com.example.smartmall.shared.api.*;
import com.example.smartmall.shared.error.*;
import java.util.Set;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(ApiPaths.BASE+"/admin/files/product-media")
public class AdminOwnedFailedMediaController {
    private final OwnedFailedMediaQueryService service;
    public AdminOwnedFailedMediaController(OwnedFailedMediaQueryService service){this.service=service;}
    @GetMapping("/failed")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<OwnedFailedMediaQueryService.Page>> list(@RequestParam MultiValueMap<String,String> query){
        if(!Set.of("page","size").containsAll(query.keySet()))throw invalid();
        int page=number(query,"page",1,200),size=number(query,"size",10,50);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.list(page,size)));
    }
    private int number(MultiValueMap<String,String> q,String name,int fallback,int max){
        if(!q.containsKey(name))return fallback;
        var values=q.get(name);if(values==null||values.size()!=1||values.getFirst()==null||!values.getFirst().matches("[1-9][0-9]{0,2}"))throw invalid();
        int value=Integer.parseInt(values.getFirst());if(value>max)throw invalid();return value;
    }
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Only single page=1..200 and size=1..50 are allowed.");}
}
