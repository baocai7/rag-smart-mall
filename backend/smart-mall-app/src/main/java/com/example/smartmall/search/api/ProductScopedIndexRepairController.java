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
@RequestMapping(value=ApiPaths.ADMIN+"/catalog/products/{productId}/index-repairs",produces=MediaType.APPLICATION_JSON_VALUE)
@PreAuthorize("hasAuthority('catalog:manage') and hasAuthority('index-job:manage')")
@io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
public class ProductScopedIndexRepairController {
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class)
            .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final ProductRebuildService service;
    public ProductScopedIndexRepairController(ProductRebuildService service){this.service=service;}

    @GetMapping("/preview")
    public ResponseEntity<ApiResponse<ProductRebuildService.RepairPreview>> preview(@PathVariable String productId,
            @io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query){
        noQuery(query);return response(HttpStatus.OK,service.previewScopedRepair(id(productId)));
    }
    @io.swagger.v3.oas.annotations.Parameters({
        @io.swagger.v3.oas.annotations.Parameter(name="cursor",in=io.swagger.v3.oas.annotations.enums.ParameterIn.QUERY,schema=@io.swagger.v3.oas.annotations.media.Schema(type="string",pattern="[1-9][0-9]{0,18}")),
        @io.swagger.v3.oas.annotations.Parameter(name="limit",in=io.swagger.v3.oas.annotations.enums.ParameterIn.QUERY,schema=@io.swagger.v3.oas.annotations.media.Schema(type="integer",minimum="1",maximum="20",defaultValue="10"))})
    @GetMapping
    public ResponseEntity<ApiResponse<ProductRebuildService.RebuildPage>> list(@PathVariable String productId,
            @io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query){
        if(!Set.of("cursor","limit").containsAll(query.keySet())||query.values().stream().anyMatch(v->v.size()!=1))throw invalid();
        Long cursor=query.containsKey("cursor")?id(query.getFirst("cursor")):null;
        long limit=query.containsKey("limit")?id(query.getFirst("limit")):10;if(limit>20)throw invalid();
        return response(HttpStatus.OK,service.listRepairs(id(productId),cursor,(int)limit));
    }
    @GetMapping("/{jobId}")
    public ResponseEntity<ApiResponse<ProductRebuildService.RebuildView>> detail(@PathVariable String productId,@PathVariable String jobId,
            @io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query){
        noQuery(query);return response(HttpStatus.OK,service.detailRepair(id(productId),id(jobId)));
    }
    @io.swagger.v3.oas.annotations.Operation(requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,
            content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=RepairRequest.class))))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="202",description="Accepted repair of the product in this path; explicit repair publication remains required")
    @PostMapping(consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ProductRebuildService.RebuildView>> request(@PathVariable String productId,
            @io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        noQuery(query);long product=id(productId);var input=object(body,Set.of("requestId","expectedActiveGeneration","expectedContractFingerprint","maxProducts","maxEmbeddingCalls","confirmation"));
        try{String value=text(input,"requestId");var uuid=UUID.fromString(value);if(!uuid.toString().equals(value))throw invalid();
            return response(HttpStatus.ACCEPTED,service.requestScopedRepair(new ProductRepairCommand(uuid,product,integer(input,"expectedActiveGeneration"),
                    text(input,"expectedContractFingerprint"),integer(input,"maxProducts"),integer(input,"maxEmbeddingCalls"),text(input,"confirmation"))));
        }catch(IllegalArgumentException e){throw invalid();}
    }
    @io.swagger.v3.oas.annotations.Operation(requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,
            content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=CancellationRequest.class))))
    @PostMapping(value="/{jobId}/cancel",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ProductRebuildService.RebuildView>> cancel(@PathVariable String productId,@PathVariable String jobId,
            @io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        noQuery(query);long product=id(productId),job=id(jobId);var input=object(body,Set.of("confirmed"));
        if(!input.path("confirmed").isBoolean()||!input.path("confirmed").booleanValue())throw invalid();
        return response(HttpStatus.OK,service.cancelRepair(product,job));
    }
    @io.swagger.v3.oas.annotations.Operation(requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,
            content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=PublicationRequest.class))))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="202",description="Publish only the confirmed repair task for this product")
    @PostMapping(value="/{jobId}/publish",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ProductRebuildService.RebuildView>> publish(@PathVariable String productId,@PathVariable String jobId,
            @io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        noQuery(query);long product=id(productId),job=id(jobId);var input=object(body,Set.of("sourceGeneration","targetGeneration","contractFingerprint","confirmation"));
        if(!"PUBLISH_REPAIR".equals(text(input,"confirmation")))throw invalid();
        try{return response(HttpStatus.ACCEPTED,service.requestRepairPublication(product,job,new ProductRebuildPublishCommand(
                integer(input,"sourceGeneration"),integer(input,"targetGeneration"),text(input,"contractFingerprint"),"PUBLISH")));
        }catch(IllegalArgumentException e){throw invalid();}
    }
    private JsonNode object(String body,Set<String> fields){
        if(body==null||body.length()>2048)throw invalid();
        try{var value=JSON.readTree(body);if(value==null||!value.isObject()||value.size()!=fields.size())throw invalid();
            var actual=new HashSet<String>();value.fieldNames().forEachRemaining(actual::add);if(!actual.equals(fields))throw invalid();return value;
        }catch(IOException e){throw invalid();}
    }
    private String text(JsonNode value,String name){var field=value.get(name);if(field==null||!field.isTextual())throw invalid();return field.textValue();}
    private int integer(JsonNode value,String name){var field=value.get(name);if(field==null||!field.isIntegralNumber()||!field.canConvertToInt())throw invalid();return field.intValue();}
    private long id(String value){try{if(value==null||!value.matches("[1-9][0-9]{0,18}"))throw invalid();return Long.parseLong(value);}catch(NumberFormatException e){throw invalid();}}
    private void noQuery(MultiValueMap<String,String> query){if(!query.isEmpty())throw invalid();}
    private <T>ResponseEntity<ApiResponse<T>> response(HttpStatus status,T data){return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(ApiResponse.ok(data));}
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid product-scoped repair confirmation or canonical identifier.");}
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductScopedIndexRepairRequest",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,
            requiredProperties={"requestId","expectedActiveGeneration","expectedContractFingerprint","maxProducts","maxEmbeddingCalls","confirmation"})
    public record RepairRequest(UUID requestId,int expectedActiveGeneration,String expectedContractFingerprint,
            int maxProducts,@io.swagger.v3.oas.annotations.media.Schema(minimum="1",maximum="4")int maxEmbeddingCalls,
            @io.swagger.v3.oas.annotations.media.Schema(allowableValues={"REPAIR"})String confirmation) { }
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductScopedIndexRepairPublication",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,
            requiredProperties={"sourceGeneration","targetGeneration","contractFingerprint","confirmation"})
    public record PublicationRequest(int sourceGeneration,int targetGeneration,String contractFingerprint,
            @io.swagger.v3.oas.annotations.media.Schema(allowableValues={"PUBLISH_REPAIR"})String confirmation) { }
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductScopedIndexRepairCancellation",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,requiredProperties={"confirmed"})
    public record CancellationRequest(@io.swagger.v3.oas.annotations.media.Schema(allowableValues={"true"})boolean confirmed) { }
}
