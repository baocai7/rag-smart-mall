package com.example.smartmall.rag.api;

import com.example.smartmall.bootstrap.security.CorsProperties;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.model.AssistantEntryGate;
import com.example.smartmall.shared.model.AssistantRequestRateGate;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(ApiPaths.BASE+"/assistant/sessions/{sessionId}/guide-proposals")
public class RagGuideProposalController {
    private final GuideProposalService service;
    private final GuideProposalTransactionService transactions;
    private final RagConversationOwnerResolver owners;
    private final CorsProperties cors;
    private final AssistantEntryGate entries;
    private final AssistantRequestRateGate rates;
    public RagGuideProposalController(GuideProposalService service,GuideProposalTransactionService transactions,
            RagConversationOwnerResolver owners,CorsProperties cors) {
        this(service,transactions,owners,cors,AssistantEntryGate.allowAll());
    }
    public RagGuideProposalController(GuideProposalService service,GuideProposalTransactionService transactions,
            RagConversationOwnerResolver owners,CorsProperties cors,AssistantEntryGate entries) {
        this(service,transactions,owners,cors,entries,AssistantRequestRateGate.allowAll());
    }
    @org.springframework.beans.factory.annotation.Autowired
    public RagGuideProposalController(GuideProposalService service,GuideProposalTransactionService transactions,
            RagConversationOwnerResolver owners,CorsProperties cors,AssistantEntryGate entries,AssistantRequestRateGate rates) {
        this.service=service;this.transactions=transactions;this.owners=owners;this.cors=cors;this.entries=entries;this.rates=rates;
    }
    @PostMapping public ResponseEntity<?> preview(@PathVariable String sessionId,@RequestBody PreviewRequest body,HttpServletRequest request) {
        var mode=body.updateMode();
        if(mode!=null && !mode.isNull() && !mode.isTextual())throw new ApiException(ErrorCode.VALIDATION_FAILED,"updateMode must be REPLACE or MERGE.");
        var owner=writer(request);entries.check(true);rates.check(request.getRemoteAddr());
        return response(service.preview(sessionId,owner,body.expectedRevision(),body.message(),mode==null || mode.isNull()?null:mode.textValue()));
    }
    @PostMapping("/confirm") public ResponseEntity<?> confirm(@PathVariable String sessionId,@RequestBody ConfirmRequest body,HttpServletRequest request) {
        boolean confirmed=body.confirmed()!=null && body.confirmed().isBoolean() && body.confirmed().booleanValue();
        var owner=writer(request);entries.check(true);
        return response(transactions.confirm(sessionId,owner,body.proposalToken(),body.expectedRevision(),confirmed));
    }
    private ConversationOwner writer(HttpServletRequest request) {
        var owner=owners.resolveExisting(request);
        String origin=request.getHeader("Origin");
        if (owner.isGuest() && (origin==null || !cors.allowedOrigins().contains(origin))) throw new ApiException(ErrorCode.ACCESS_DENIED,"A trusted Origin is required for guest guide writes.");
        return owner;
    }
    private <T> ResponseEntity<ApiResponse<T>> response(T value) { return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(value)); }
    public record PreviewRequest(String expectedRevision,String message,com.fasterxml.jackson.databind.JsonNode updateMode) { }
    public record ConfirmRequest(String proposalToken,String expectedRevision,com.fasterxml.jackson.databind.JsonNode confirmed) { }
}
