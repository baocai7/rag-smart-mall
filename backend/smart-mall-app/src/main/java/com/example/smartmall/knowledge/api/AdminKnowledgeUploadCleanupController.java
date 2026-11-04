package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.application.OwnedKnowledgeUploadCleanupService;
import com.example.smartmall.file.application.KnowledgeUploadCleanupTransactions.*;
import com.example.smartmall.shared.api.*;
import com.example.smartmall.shared.error.*;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import java.io.IOException;
import java.util.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(value=ApiPaths.ADMIN+"/knowledge/uploads",produces=MediaType.APPLICATION_JSON_VALUE)
@PreAuthorize("hasAuthority('knowledge:manage')")
@io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
public class AdminKnowledgeUploadCleanupController {
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class).with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final OwnedKnowledgeUploadCleanupService service;
    public AdminKnowledgeUploadCleanupController(OwnedKnowledgeUploadCleanupService service){this.service=service;}
    @GetMapping
    public ResponseEntity<ApiResponse<Page>> list(@RequestParam MultiValueMap<String,String> query){
        if(!Set.of("cursor","limit").containsAll(query.keySet())||query.values().stream().anyMatch(v -> v.size()!=1))throw invalid();
        Long cursor=query.containsKey("cursor")?id(query.getFirst("cursor")):null;int limit=10;
        if(query.containsKey("limit")){long n=id(query.getFirst("limit"));if(n>20)throw invalid();limit=(int)n;}
        return ok(service.list(cursor,limit));
    }
    @GetMapping("/{fileId}")
    public ResponseEntity<ApiResponse<View>> detail(@PathVariable String fileId,@RequestParam MultiValueMap<String,String> query){noQuery(query);return ok(service.detail(id(fileId)));}
    @PostMapping(value="/{fileId}/cleanup",consumes=MediaType.APPLICATION_JSON_VALUE)
    @io.swagger.v3.oas.annotations.Operation(summary="Explicitly clean one unregistered owned knowledge upload; repeats inspect the same durable intent",requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=CleanupRequest.class))))
    public ResponseEntity<ApiResponse<View>> cleanup(@PathVariable String fileId,@RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        noQuery(query);long value=id(fileId);
        if(body==null||body.length()>2048)throw invalid();
        try{JsonNode input=JSON.readTree(body);if(input==null||!input.isObject()||input.size()!=2||!input.has("fingerprint")||!input.has("confirmation")||!input.path("fingerprint").isTextual()||!input.path("confirmation").isTextual())throw invalid();
            String fingerprint=input.path("fingerprint").textValue();if(!fingerprint.matches("[0-9a-f]{64}")||!"DELETE_UNREGISTERED_UPLOAD".equals(input.path("confirmation").textValue()))throw invalid();
            return ok(service.cleanup(value,fingerprint));
        }catch(IOException exception){throw invalid();}
    }
    private long id(String text){try{if(text==null||!text.matches("[1-9][0-9]{0,18}"))throw invalid();return Long.parseLong(text);}catch(NumberFormatException exception){throw invalid();}}
    private void noQuery(MultiValueMap<String,String> query){if(!query.isEmpty())throw invalid();}
    private <T>ResponseEntity<ApiResponse<T>> ok(T data){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(data));}
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Use canonical IDs, the documented query fields and the exact fingerprint and cleanup confirmation.");}
    @io.swagger.v3.oas.annotations.media.Schema(name="OwnedKnowledgeUploadCleanupRequest",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,requiredProperties={"fingerprint","confirmation"})
    public record CleanupRequest(@io.swagger.v3.oas.annotations.media.Schema(pattern="[0-9a-f]{64}")String fingerprint,@io.swagger.v3.oas.annotations.media.Schema(allowableValues={"DELETE_UNREGISTERED_UPLOAD"})String confirmation){}
}
