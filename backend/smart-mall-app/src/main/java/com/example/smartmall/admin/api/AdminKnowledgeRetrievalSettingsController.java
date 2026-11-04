package com.example.smartmall.admin.api;

import com.example.smartmall.admin.application.KnowledgeRetrievalSettingsService;
import com.example.smartmall.shared.api.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.model.KnowledgeRetrievalSettings;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(ApiPaths.ADMIN+"/platform/knowledge-retrieval-settings")
@PreAuthorize("hasAuthority('config:manage')")
public class AdminKnowledgeRetrievalSettingsController {
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class)
            .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final KnowledgeRetrievalSettingsService service;
    public AdminKnowledgeRetrievalSettingsController(KnowledgeRetrievalSettingsService service){this.service=service;}
    @GetMapping
    public ResponseEntity<ApiResponse<KnowledgeRetrievalSettingsService.Snapshot>> read(@RequestParam MultiValueMap<String,String> query){
        if(!query.isEmpty())throw invalid();return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.read()));
    }
    @PostMapping(consumes="application/json")
    public ResponseEntity<ApiResponse<KnowledgeRetrievalSettingsService.Effective>> publish(@RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        if(!query.isEmpty() || body==null || body.length()>1024)throw invalid();
        JsonNode n;try{n=JSON.readTree(body);}catch(java.io.IOException ex){throw invalid();}
        if(n==null || !n.isObject() || n.size()!=5 || !n.has("confirmed") || !n.get("confirmed").isBoolean() || !n.get("confirmed").booleanValue()
                || !integer(n.get("expectedVersion")) || !integer(n.get("bm25TopK")) || !integer(n.get("knnTopK")) || !n.has("similarityThreshold") || !n.get("similarityThreshold").isNumber())throw invalid();
        KnowledgeRetrievalSettings settings;
        try{settings=new KnowledgeRetrievalSettings(n.get("similarityThreshold").decimalValue(),n.get("bm25TopK").intValue(),n.get("knnTopK").intValue());}
        catch(IllegalArgumentException ex){throw invalid();}
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.publish(n.get("expectedVersion").intValue(),settings)));
    }
    private boolean integer(JsonNode n){return n!=null && n.isIntegralNumber() && n.canConvertToInt();}
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Only confirmed=true, expectedVersion, similarityThreshold, bm25TopK, knnTopK are accepted without query parameters.");}
}
