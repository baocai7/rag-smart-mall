package com.example.smartmall.file.api;

import com.example.smartmall.file.application.OwnedFailedMediaRecoveryService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(ApiPaths.BASE+"/admin/files")
public class AdminFailedMediaRecoveryController {
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class)
            .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final OwnedFailedMediaRecoveryService service;
    public AdminFailedMediaRecoveryController(OwnedFailedMediaRecoveryService service){this.service=service;}

    @PostMapping(value="/{fileId}/recovery",consumes="application/json")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<Receipt>> recover(@PathVariable String fileId,@RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        if(!query.isEmpty()||body.length()>128)throw invalid();
        long id;
        try {if(!fileId.matches("[1-9][0-9]{0,18}"))throw invalid();id=Long.parseLong(fileId);}catch(NumberFormatException e){throw invalid();}
        JsonNode input;
        try {input=JSON.readTree(body);}catch(java.io.IOException e){throw invalid();}
        if(input==null||!input.isObject()||input.size()!=1||!input.has("confirmed")||!input.get("confirmed").isBoolean()||!input.get("confirmed").booleanValue())throw invalid();
        var result=service.recover(id,true);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(new Receipt(Long.toString(id),result.name())));
    }
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Only a positive fileId and JSON confirmed=true are accepted; query parameters are not allowed.");}
    public record Receipt(String fileId,String recoveryState){}
}
