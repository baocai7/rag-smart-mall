package com.example.smartmall.rag.api;

import com.example.smartmall.bootstrap.security.CorsProperties;
import com.example.smartmall.rag.application.GuideStateService;
import com.example.smartmall.rag.application.RagConversationOwnerResolver;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.GuideSlots;
import com.example.smartmall.rag.domain.GuideStateSnapshot;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(ApiPaths.BASE+"/assistant/sessions/{sessionId}/guide-state")
public class RagGuideStateController {
    private final GuideStateService service;
    private final RagConversationOwnerResolver owners;
    private final CorsProperties cors;
    public RagGuideStateController(GuideStateService service,RagConversationOwnerResolver owners,CorsProperties cors){this.service=service;this.owners=owners;this.cors=cors;}
    @GetMapping public ResponseEntity<ApiResponse<GuideStateSnapshot>> read(@PathVariable String sessionId,HttpServletRequest request){
        return response(service.read(sessionId,owners.resolveExisting(request)));
    }
    @PutMapping public ResponseEntity<ApiResponse<GuideStateSnapshot>> replace(@PathVariable String sessionId,
            @RequestBody ReplaceRequest body,HttpServletRequest request){
        return response(service.replaceSlots(sessionId,writer(request),body.expectedRevision(),body.guideSlots()));
    }
    @PostMapping("/reset") public ResponseEntity<ApiResponse<GuideStateSnapshot>> reset(@PathVariable String sessionId,
            @RequestBody ResetRequest body,HttpServletRequest request){
        return response(service.reset(sessionId,writer(request),body.expectedRevision()));
    }
    private ConversationOwner writer(HttpServletRequest request){
        var owner=owners.resolveExisting(request);
        String origin=request.getHeader("Origin");
        if (owner.isGuest() && (origin==null || !cors.allowedOrigins().contains(origin))) {
            throw new ApiException(ErrorCode.ACCESS_DENIED,"A trusted Origin is required for guest guide writes.");
        }
        return owner;
    }
    private ResponseEntity<ApiResponse<GuideStateSnapshot>> response(GuideStateSnapshot state){
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(state));
    }
    public record ReplaceRequest(String expectedRevision,GuideSlots guideSlots){}
    public record ResetRequest(String expectedRevision){}
}
