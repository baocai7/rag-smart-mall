package com.example.smartmall.rag.api;

import com.example.smartmall.rag.application.RagConversationOwnerResolver;
import com.example.smartmall.rag.application.RagConversationService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/assistant/sessions")
public class RagSessionController {

    private final RagConversationService conversationService;
    private final RagConversationOwnerResolver ownerResolver;

    public RagSessionController(RagConversationService conversationService,
            RagConversationOwnerResolver ownerResolver) {
        this.conversationService = conversationService;
        this.ownerResolver = ownerResolver;
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<RagSessionResponse>> create(
            @Valid @RequestBody(required = false) CreateRagSessionRequest request) {
        CreateRagSessionRequest safeRequest = request == null
                ? new CreateRagSessionRequest(null, null) : request;
        var session = conversationService.createSession(ownerResolver.requireAuthenticatedOwner(),
                safeRequest.productId(), safeRequest.title());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(RagSessionResponse.from(session)));
    }
}
