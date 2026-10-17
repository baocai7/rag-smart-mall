package com.example.smartmall.rag.api;

import com.example.smartmall.rag.application.RagConversationOwnerResolver;
import com.example.smartmall.rag.application.RagConversationService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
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
    public ResponseEntity<ApiResponse<RagSessionResponse>> create(
            @Valid @RequestBody(required = false) CreateRagSessionRequest request,
            HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        CreateRagSessionRequest safeRequest = request == null
                ? new CreateRagSessionRequest(null, null) : request;
        var session = conversationService.createSession(ownerResolver.resolve(httpRequest, httpResponse),
                safeRequest.productId(), safeRequest.title());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(RagSessionResponse.from(session)));
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<RagSessionPageResponse>> list(
            @RequestParam(defaultValue = "20") int limit) {
        var sessions = conversationService.listSessions(ownerResolver.requireAuthenticatedOwner(), limit);
        return ResponseEntity.ok(ApiResponse.ok(RagSessionPageResponse.from(sessions, limit)));
    }

    @GetMapping("/{sessionId}/messages")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<RagMessagePageResponse>> messages(
            @PathVariable String sessionId,
            @RequestParam(defaultValue = "50") int limit) {
        var messages = conversationService.listMessages(sessionId,
                ownerResolver.requireAuthenticatedOwner(), limit);
        return ResponseEntity.ok(ApiResponse.ok(RagMessagePageResponse.from(messages, limit)));
    }

    @DeleteMapping("/{sessionId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable String sessionId) {
        conversationService.deleteSession(sessionId, ownerResolver.requireAuthenticatedOwner());
        return ResponseEntity.ok(ApiResponse.ok(null));
    }
}
