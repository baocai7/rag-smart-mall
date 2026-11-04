package com.example.smartmall.admin.api;

import com.example.smartmall.admin.application.AnswerCitationSettingsService;
import com.example.smartmall.shared.api.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.model.AnswerCitationLimit;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(ApiPaths.ADMIN+"/platform/answer-citation-settings")
@PreAuthorize("hasAuthority('config:manage')")
public class AdminAnswerCitationSettingsController {
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class)
            .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final AnswerCitationSettingsService service;
    public AdminAnswerCitationSettingsController(AnswerCitationSettingsService service){this.service=service;}
    @GetMapping
    public ResponseEntity<ApiResponse<AnswerCitationSettingsService.Snapshot>> read(@RequestParam MultiValueMap<String,String> query) {
        if(!query.isEmpty()) throw invalid();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.read()));
    }
    @PostMapping(consumes="application/json")
    public ResponseEntity<ApiResponse<AnswerCitationSettingsService.Effective>> publish(@RequestParam MultiValueMap<String,String> query,@RequestBody String body) {
        if(!query.isEmpty() || body==null || body.length()>1024) throw invalid();
        JsonNode n;
        try {n=JSON.readTree(body);}catch(java.io.IOException e){throw invalid();}
        if(n==null || !n.isObject() || n.size()!=3 || !n.has("confirmed") || !n.get("confirmed").isBoolean() || !n.get("confirmed").booleanValue()
                || !integer(n.get("expectedVersion")) || !integer(n.get("maxCitations"))) throw invalid();
        AnswerCitationLimit limits;
        try {limits=new AnswerCitationLimit(n.get("maxCitations").intValue());}
        catch(IllegalArgumentException e){throw invalid();}
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.publish(n.get("expectedVersion").intValue(),limits)));
    }
    private boolean integer(JsonNode n){return n!=null && n.isIntegralNumber() && n.canConvertToInt();}
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Only confirmed=true, expectedVersion, maxCitations are accepted, without query parameters.");}
}
