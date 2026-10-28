package com.example.smartmall.admin.api;

import com.example.smartmall.admin.application.AssistantEntrySettingsService;
import com.example.smartmall.shared.api.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.model.AssistantEntryFlags;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(ApiPaths.ADMIN+"/platform/assistant-entry-settings")
@PreAuthorize("hasAuthority('config:manage')")
public class AdminAssistantEntrySettingsController {
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class).with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final AssistantEntrySettingsService service;
    public AdminAssistantEntrySettingsController(AssistantEntrySettingsService service){this.service=service;}
    @GetMapping public ResponseEntity<ApiResponse<AssistantEntrySettingsService.Snapshot>> read(@RequestParam MultiValueMap<String,String> query){if(!query.isEmpty())throw invalid();return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.read()));}
    @PostMapping(consumes="application/json") public ResponseEntity<ApiResponse<AssistantEntrySettingsService.Effective>> publish(@RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        if(!query.isEmpty()||body==null||body.length()>512)throw invalid();JsonNode n;
        try{n=JSON.readTree(body);}catch(java.io.IOException e){throw invalid();}
        if(n==null||!n.isObject()||n.size()!=5||!bool(n.get("confirmed"))||!n.get("confirmed").booleanValue()||!integer(n.get("expectedVersion"))||!bool(n.get("aiChat"))||!bool(n.get("aiGuide"))||!bool(n.get("guestAiChat")))throw invalid();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.publish(n.get("expectedVersion").intValue(),new AssistantEntryFlags(n.get("aiChat").booleanValue(),n.get("aiGuide").booleanValue(),n.get("guestAiChat").booleanValue()))));
    }
    private boolean bool(JsonNode n){return n!=null&&n.isBoolean();}
    private boolean integer(JsonNode n){return n!=null&&n.isIntegralNumber()&&n.canConvertToInt();}
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Only confirmed=true, expectedVersion and the three boolean entry flags are accepted without query parameters.");}
}
