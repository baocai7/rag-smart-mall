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
@RequestMapping(value=ApiPaths.ADMIN+"/catalog/index-repairs",produces=MediaType.APPLICATION_JSON_VALUE)
@PreAuthorize("hasAuthority('maintenance:manage')")
@io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
public class AdminProductRepairController {
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class)
            .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final ProductRebuildService service;
    public AdminProductRepairController(ProductRebuildService service){this.service=service;}

    @io.swagger.v3.oas.annotations.Parameter(name="productId",in=io.swagger.v3.oas.annotations.enums.ParameterIn.QUERY,required=true,
            schema=@io.swagger.v3.oas.annotations.media.Schema(type="string",pattern="[1-9][0-9]{0,18}"))
    @GetMapping("/preview")
    public ResponseEntity<ApiResponse<ProductRebuildService.RepairPreview>> preview(@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query){
        if(!query.keySet().equals(Set.of("productId"))||query.get("productId").size()!=1)throw invalid();
        return response(HttpStatus.OK,service.previewRepair(id(query.getFirst("productId"))));
    }
    @io.swagger.v3.oas.annotations.Operation(requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,
            content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=RepairRequest.class))))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="202",description="Accepted repair generation; explicit publication remains required")
    @PostMapping(consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ProductRebuildService.RebuildView>> request(@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        noQuery(query);var input=object(body,Set.of("requestId","productId","expectedActiveGeneration","expectedContractFingerprint","maxProducts","maxEmbeddingCalls","confirmation"));
        try{
            String value=text(input,"requestId");UUID requestId=UUID.fromString(value);if(!requestId.toString().equals(value))throw invalid();
            return response(HttpStatus.ACCEPTED,service.requestRepair(new ProductRepairCommand(requestId,id(text(input,"productId")),integer(input,"expectedActiveGeneration"),
                    text(input,"expectedContractFingerprint"),integer(input,"maxProducts"),integer(input,"maxEmbeddingCalls"),text(input,"confirmation"))));
        }catch(IllegalArgumentException e){throw invalid();}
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
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid repair request; use the documented fields, canonical identifiers and explicit confirmation.");}
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexRepairRequest",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,
            requiredProperties={"requestId","productId","expectedActiveGeneration","expectedContractFingerprint","maxProducts","maxEmbeddingCalls","confirmation"})
    public record RepairRequest(UUID requestId,@io.swagger.v3.oas.annotations.media.Schema(pattern="[1-9][0-9]{0,18}")String productId,
            int expectedActiveGeneration,String expectedContractFingerprint,int maxProducts,
            @io.swagger.v3.oas.annotations.media.Schema(minimum="1",maximum="4")int maxEmbeddingCalls,
            @io.swagger.v3.oas.annotations.media.Schema(allowableValues={"REPAIR"})String confirmation) { }
}
