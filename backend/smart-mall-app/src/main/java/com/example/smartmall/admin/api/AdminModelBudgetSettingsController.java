package com.example.smartmall.admin.api;

import com.example.smartmall.admin.application.ModelBudgetSettingsService;
import com.example.smartmall.shared.api.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.model.ModelCallBudgetLimits;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(ApiPaths.ADMIN+"/platform/model-call-budget-settings")
@PreAuthorize("hasAuthority('config:manage')")
public class AdminModelBudgetSettingsController {
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class)
            .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final ModelBudgetSettingsService service;
    public AdminModelBudgetSettingsController(ModelBudgetSettingsService service){this.service=service;}
    @GetMapping
    public ResponseEntity<ApiResponse<ModelBudgetSettingsService.Snapshot>> read(@RequestParam MultiValueMap<String,String> query) {
        if(!query.isEmpty()) throw invalid();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.read()));
    }
    @PostMapping(consumes="application/json")
    public ResponseEntity<ApiResponse<ModelBudgetSettingsService.Effective>> publish(@RequestParam MultiValueMap<String,String> query,@RequestBody String body) {
        if(!query.isEmpty() || body==null || body.length()>1024) throw invalid();
        JsonNode n;
        try {n=JSON.readTree(body);}catch(java.io.IOException e){throw invalid();}
        if(n==null || !n.isObject() || n.size()!=4 || !n.has("confirmed") || !n.get("confirmed").isBoolean() || !n.get("confirmed").booleanValue()
                || !integer(n.get("expectedVersion")) || !integer(n.get("chatCalls")) || !integer(n.get("embeddingCalls"))) throw invalid();
        ModelCallBudgetLimits limits;
        try {limits=new ModelCallBudgetLimits(n.get("chatCalls").intValue(),n.get("embeddingCalls").intValue());}
        catch(IllegalArgumentException e){throw invalid();}
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.publish(n.get("expectedVersion").intValue(),limits)));
    }
    private boolean integer(JsonNode n){return n!=null && n.isIntegralNumber() && n.canConvertToInt();}
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Only confirmed=true, expectedVersion, chatCalls and embeddingCalls are accepted, without query parameters.");}
}
