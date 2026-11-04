package com.example.smartmall.admin.api;

import com.example.smartmall.admin.application.AssistantRequestRateSettingsService;
import com.example.smartmall.shared.api.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.model.AssistantRequestRateLimits;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(ApiPaths.ADMIN+"/platform/assistant-request-rate-settings")
@PreAuthorize("hasAuthority('config:manage')")
public class AdminAssistantRequestRateSettingsController {
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class)
            .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final AssistantRequestRateSettingsService service;
    public AdminAssistantRequestRateSettingsController(AssistantRequestRateSettingsService service){this.service=service;}
    @GetMapping
    public ResponseEntity<ApiResponse<AssistantRequestRateSettingsService.Snapshot>> read(@RequestParam MultiValueMap<String,String> query) {
        if(!query.isEmpty()) throw invalid();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.read()));
    }
    @PostMapping(consumes="application/json")
    public ResponseEntity<ApiResponse<AssistantRequestRateSettingsService.Effective>> publish(@RequestParam MultiValueMap<String,String> query,@RequestBody String body) {
        if(!query.isEmpty() || body==null || body.length()>1024) throw invalid();
        JsonNode n;
        try {n=JSON.readTree(body);}catch(java.io.IOException e){throw invalid();}
        if(n==null || !n.isObject() || n.size()!=4 || !n.has("confirmed") || !n.get("confirmed").isBoolean() || !n.get("confirmed").booleanValue()
                || !integer(n.get("expectedVersion")) || !integer(n.get("guestRequestsPerHour")) || !integer(n.get("userRequestsPerHour"))) throw invalid();
        AssistantRequestRateLimits limits;
        try {limits=new AssistantRequestRateLimits(n.get("guestRequestsPerHour").intValue(),n.get("userRequestsPerHour").intValue());}
        catch(IllegalArgumentException e){throw invalid();}
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.publish(n.get("expectedVersion").intValue(),limits)));
    }
    private boolean integer(JsonNode n){return n!=null && n.isIntegralNumber() && n.canConvertToInt();}
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Only confirmed=true, expectedVersion, guestRequestsPerHour and userRequestsPerHour are accepted, without query parameters.");}
}
