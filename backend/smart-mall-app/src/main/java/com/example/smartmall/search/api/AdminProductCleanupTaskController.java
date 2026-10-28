package com.example.smartmall.search.api;

import com.example.smartmall.search.application.ProductCleanupAdmissionService;
import com.example.smartmall.search.application.ProductCleanupReconciliationService;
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
@RequestMapping(value=ApiPaths.ADMIN+"/catalog/index-cleanups",produces=MediaType.APPLICATION_JSON_VALUE)
@PreAuthorize("hasAuthority('maintenance:manage')")
@io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
public class AdminProductCleanupTaskController {
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class).with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final ProductCleanupAdmissionService service;
    private final ProductCleanupReconciliationService reconciliation;
    public AdminProductCleanupTaskController(ProductCleanupAdmissionService service,ProductCleanupReconciliationService reconciliation){this.service=service;this.reconciliation=reconciliation;}
    @io.swagger.v3.oas.annotations.Parameters({
        @io.swagger.v3.oas.annotations.Parameter(name="cursor",in=io.swagger.v3.oas.annotations.enums.ParameterIn.QUERY,schema=@io.swagger.v3.oas.annotations.media.Schema(type="string",pattern="[1-9][0-9]{0,18}")),
        @io.swagger.v3.oas.annotations.Parameter(name="limit",in=io.swagger.v3.oas.annotations.enums.ParameterIn.QUERY,schema=@io.swagger.v3.oas.annotations.media.Schema(type="integer",minimum="1",maximum="20",defaultValue="10"))})
    @GetMapping
    public ResponseEntity<ApiResponse<ProductCleanupAdmissionService.TaskPage>> list(@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query){if(!Set.of("cursor","limit").containsAll(query.keySet())||query.values().stream().anyMatch(v->v.size()!=1))throw invalid();Long cursor=query.containsKey("cursor")?id(query.getFirst("cursor")):null;int limit=10;if(query.containsKey("limit")){long n=id(query.getFirst("limit"));if(n>20)throw invalid();limit=(int)n;}return response(HttpStatus.OK,service.list(cursor,limit));}
    @GetMapping("/{taskId}")
    public ResponseEntity<ApiResponse<ProductCleanupAdmissionService.TaskView>> detail(@PathVariable String taskId,@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query){noQuery(query);return response(HttpStatus.OK,service.detail(id(taskId)));}
    @io.swagger.v3.oas.annotations.Operation(requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=DeletionRequest.class))))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="202",description="Accepted one exact confirmed index incarnation")
    @PostMapping(consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ProductCleanupAdmissionService.TaskView>> request(@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query,@RequestBody String body){noQuery(query);var input=object(body,Set.of("requestId","sourceJobId","physicalIndex","indexUuid","candidateFingerprint","confirmation"));try{String value=text(input,"requestId");var uuid=UUID.fromString(value);if(!uuid.toString().equals(value))throw invalid();return response(HttpStatus.ACCEPTED,service.request(new ProductCleanupCommand(uuid,id(text(input,"sourceJobId")),text(input,"physicalIndex"),text(input,"indexUuid"),text(input,"candidateFingerprint"),text(input,"confirmation"))));}catch(IllegalArgumentException e){throw invalid();}}
    @io.swagger.v3.oas.annotations.Operation(requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=CancellationRequest.class))))
    @PostMapping(value="/{taskId}/cancel",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ProductCleanupAdmissionService.TaskView>> cancel(@PathVariable String taskId,@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query,@RequestBody String body){noQuery(query);long id=id(taskId);var input=object(body,Set.of("confirmed"));if(!input.path("confirmed").isBoolean()||!input.path("confirmed").asBoolean())throw invalid();return response(HttpStatus.OK,service.cancel(id));}
    @io.swagger.v3.oas.annotations.Operation(requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=ReauthorizationRequest.class))))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="202",description="Reauthorize a review-required task after a fresh eligible preview")
    @PostMapping(value="/{taskId}/resume",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ProductCleanupAdmissionService.TaskView>> resume(@PathVariable String taskId,@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query,@RequestBody String body){noQuery(query);long id=id(taskId);var input=object(body,Set.of("physicalIndex","indexUuid","candidateFingerprint","confirmation"));try{return response(HttpStatus.ACCEPTED,service.resume(id,new ProductCleanupResumeCommand(text(input,"physicalIndex"),text(input,"indexUuid"),text(input,"candidateFingerprint"),text(input,"confirmation"))));}catch(IllegalArgumentException e){throw invalid();}}
    @GetMapping("/{taskId}/reconciliation-preview")
    public ResponseEntity<ApiResponse<ProductCleanupReconciliationService.ReconciliationPreview>> reconciliationPreview(@PathVariable String taskId,@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query){noQuery(query);return response(HttpStatus.OK,reconciliation.preview(id(taskId)));}
    @io.swagger.v3.oas.annotations.Operation(summary="Confirm only that the originally authorized UUID is absent; this action never sends DELETE",requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=AbsenceConfirmation.class))))
    @PostMapping(value="/{taskId}/reconcile",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ProductCleanupAdmissionService.TaskView>> reconcile(@PathVariable String taskId,@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query,@RequestBody String body){noQuery(query);long id=id(taskId);var input=object(body,Set.of("physicalIndex","indexUuid","observedIndexUuid","observationFingerprint","confirmation"));try{var current=input.get("observedIndexUuid");if(!current.isNull()&&!current.isTextual())throw invalid();return response(HttpStatus.OK,reconciliation.confirm(id,new ProductCleanupAbsenceConfirmation(text(input,"physicalIndex"),text(input,"indexUuid"),current.isNull()?null:current.textValue(),text(input,"observationFingerprint"),text(input,"confirmation"))));}catch(IllegalArgumentException e){throw invalid();}}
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
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid cleanup request; use the documented fields, canonical identifiers and explicit confirmation.");}
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexDeletionRequest",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,requiredProperties={"requestId","sourceJobId","physicalIndex","indexUuid","candidateFingerprint","confirmation"})
    public record DeletionRequest(UUID requestId,String sourceJobId,String physicalIndex,String indexUuid,String candidateFingerprint,@io.swagger.v3.oas.annotations.media.Schema(allowableValues={"DELETE_INDEX"})String confirmation) { }
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexDeletionCancellation",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,requiredProperties={"confirmed"})
    public record CancellationRequest(@io.swagger.v3.oas.annotations.media.Schema(allowableValues={"true"})boolean confirmed) { }
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexDeletionReauthorization",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,requiredProperties={"physicalIndex","indexUuid","candidateFingerprint","confirmation"})
    public record ReauthorizationRequest(String physicalIndex,String indexUuid,String candidateFingerprint,@io.swagger.v3.oas.annotations.media.Schema(allowableValues={"DELETE_INDEX"})String confirmation) { }    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexCleanupAbsenceConfirmation",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,requiredProperties={"physicalIndex","indexUuid","observedIndexUuid","observationFingerprint","confirmation"})
    public record AbsenceConfirmation(String physicalIndex,String indexUuid,@io.swagger.v3.oas.annotations.media.Schema(nullable=true)String observedIndexUuid,String observationFingerprint,@io.swagger.v3.oas.annotations.media.Schema(allowableValues={"CONFIRM_ORIGINAL_ABSENT"})String confirmation) { }

}
