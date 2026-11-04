package com.example.smartmall.rag.api;

import com.example.smartmall.rag.application.RagConversationOwnerResolver;
import com.example.smartmall.rag.application.RagConversationService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/assistant/feedback")
public class RagFeedbackController {

    private final RagConversationService conversationService;
    private final RagConversationOwnerResolver ownerResolver;

    public RagFeedbackController(RagConversationService conversationService,
            RagConversationOwnerResolver ownerResolver) {
        this.conversationService = conversationService;
        this.ownerResolver = ownerResolver;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<RagFeedbackResponse>> create(
            @Valid @RequestBody CreateRagFeedbackRequest request, HttpServletRequest httpRequest) {
        var feedback = conversationService.saveFeedback(request.messageId(),
                ownerResolver.resolveExisting(httpRequest), request.rating(), request.reason(), request.comment());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(RagFeedbackResponse.from(feedback)));
    }
}
