package com.example.smartmall.search.api;

import com.example.smartmall.search.application.ProductRebuildService;
import com.example.smartmall.search.domain.*;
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
@RequestMapping(value=ApiPaths.ADMIN+"/catalog/index-rebuilds",produces=MediaType.APPLICATION_JSON_VALUE)
@PreAuthorize("hasAuthority('maintenance:manage')")
@io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
public class AdminProductRebuildController {
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class)
            .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final ProductRebuildService service;
    public AdminProductRebuildController(ProductRebuildService service){this.service=service;}

    @GetMapping("/preview")
    public ResponseEntity<ApiResponse<ProductRebuildService.RebuildPreview>> preview(@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query){
        noQuery(query);return response(HttpStatus.OK,service.preview());
    }
    @io.swagger.v3.oas.annotations.Parameters({
        @io.swagger.v3.oas.annotations.Parameter(name="cursor",in=io.swagger.v3.oas.annotations.enums.ParameterIn.QUERY,description="Last returned canonical job ID; omitted for first page",schema=@io.swagger.v3.oas.annotations.media.Schema(type="string",pattern="[1-9][0-9]{0,18}")),
        @io.swagger.v3.oas.annotations.Parameter(name="limit",in=io.swagger.v3.oas.annotations.enums.ParameterIn.QUERY,description="Page size, default20 and maximum50",schema=@io.swagger.v3.oas.annotations.media.Schema(type="integer",minimum="1",maximum="50",defaultValue="20"))})
    @GetMapping
    public ResponseEntity<ApiResponse<ProductRebuildService.RebuildPage>> list(@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query){
        if(!Set.of("cursor","limit").containsAll(query.keySet())||query.values().stream().anyMatch(v->v.size()!=1))throw invalid();
        Long cursor=query.containsKey("cursor")?id(query.getFirst("cursor")):null;
        int limit=20;if(query.containsKey("limit")){long value=id(query.getFirst("limit"));if(value>50)throw invalid();limit=(int)value;}
        return response(HttpStatus.OK,service.list(cursor,limit));
    }
    @GetMapping("/{jobId}")
    public ResponseEntity<ApiResponse<ProductRebuildService.RebuildView>> detail(@PathVariable String jobId,@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query){
        noQuery(query);return response(HttpStatus.OK,service.detail(id(jobId)));
    }
    @io.swagger.v3.oas.annotations.Operation(requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=RebuildRequest.class))))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="202",description="Accepted rebuild job, including request replay")
    @PostMapping(consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ProductRebuildService.RebuildView>> request(@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        noQuery(query);var input=object(body,Set.of("requestId","expectedActiveGeneration","expectedContractFingerprint","maxProducts","maxEmbeddingCalls","confirmation"));
        try{
            String requestId=text(input,"requestId");UUID uuid=UUID.fromString(requestId);if(!uuid.toString().equals(requestId))throw invalid();
            var command=new ProductRebuildCommand(uuid,integer(input,"expectedActiveGeneration"),text(input,"expectedContractFingerprint"),integer(input,"maxProducts"),integer(input,"maxEmbeddingCalls"),text(input,"confirmation"));
            return response(HttpStatus.ACCEPTED,service.request(command));
        }catch(IllegalArgumentException e){throw invalid();}
    }
    @io.swagger.v3.oas.annotations.Operation(requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=CancellationRequest.class))))
    @PostMapping(value="/{jobId}/cancel",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ProductRebuildService.RebuildView>> cancel(@PathVariable String jobId,@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        noQuery(query);long id=id(jobId);var input=object(body,Set.of("confirmed"));
        if(!input.get("confirmed").isBoolean()||!input.get("confirmed").booleanValue())throw invalid();
        return response(HttpStatus.OK,service.cancel(id));
    }
    @io.swagger.v3.oas.annotations.Operation(requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=PublicationRequest.class))))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="202",description="Accepted explicit publication, including natural replay")
    @PostMapping(value="/{jobId}/publish",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ProductRebuildService.RebuildView>> publish(@PathVariable String jobId,@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        noQuery(query);long id=id(jobId);var input=object(body,Set.of("sourceGeneration","targetGeneration","contractFingerprint","confirmation"));
        try{return response(HttpStatus.ACCEPTED,service.requestPublication(id,new ProductRebuildPublishCommand(integer(input,"sourceGeneration"),integer(input,"targetGeneration"),text(input,"contractFingerprint"),text(input,"confirmation"))));}
        catch(IllegalArgumentException e){throw invalid();}
    }
    private JsonNode object(String body,Set<String> fields){
        if(body==null||body.length()>2048)throw invalid();
        try{JsonNode value=JSON.readTree(body);if(value==null||!value.isObject()||value.size()!=fields.size())throw invalid();
            var actual=new HashSet<String>();value.fieldNames().forEachRemaining(actual::add);if(!actual.equals(fields))throw invalid();return value;
        }catch(IOException e){throw invalid();}
    }
    private String text(JsonNode value,String name){var field=value.get(name);if(field==null||!field.isTextual())throw invalid();return field.textValue();}
    private int integer(JsonNode value,String name){var field=value.get(name);if(field==null||!field.isIntegralNumber()||!field.canConvertToInt())throw invalid();return field.intValue();}
    private long id(String value){try{if(value==null||!value.matches("[1-9][0-9]{0,18}"))throw invalid();return Long.parseLong(value);}catch(NumberFormatException e){throw invalid();}}
    private void noQuery(MultiValueMap<String,String> query){if(!query.isEmpty())throw invalid();}
    private <T>ResponseEntity<ApiResponse<T>> response(HttpStatus status,T data){return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(ApiResponse.ok(data));}
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid rebuild request; use the documented fields, canonical identifiers and explicit confirmation.");}
    // Documentation schemas; strict parsing above also rejects duplicates and trailing JSON.
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductRebuildRequest",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,requiredProperties={"requestId","expectedActiveGeneration","expectedContractFingerprint","maxProducts","maxEmbeddingCalls","confirmation"})
    public record RebuildRequest(UUID requestId,int expectedActiveGeneration,String expectedContractFingerprint,int maxProducts,int maxEmbeddingCalls,@io.swagger.v3.oas.annotations.media.Schema(allowableValues={"REBUILD"})String confirmation) { }
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductRebuildPublicationRequest",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,requiredProperties={"sourceGeneration","targetGeneration","contractFingerprint","confirmation"})
    public record PublicationRequest(int sourceGeneration,int targetGeneration,String contractFingerprint,@io.swagger.v3.oas.annotations.media.Schema(allowableValues={"PUBLISH"})String confirmation) { }
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductRebuildCancellationRequest",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,requiredProperties={"confirmed"})
    public record CancellationRequest(@io.swagger.v3.oas.annotations.media.Schema(allowableValues={"true"})boolean confirmed) { }

}
