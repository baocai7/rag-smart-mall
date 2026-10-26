package com.example.smartmall.support.api;

import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.support.application.SupportConversationQueryService;
import com.example.smartmall.support.domain.SupportConversationPage;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.ADMIN + "/cs/conversations")
@PreAuthorize("hasAuthority('cs-conversation:read')")
public class AdminSupportConversationController {
    private final SupportConversationQueryService service;
    public AdminSupportConversationController(SupportConversationQueryService service) { this.service = service; }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse>> list(
            @RequestParam(required=false) String from, @RequestParam(required=false) String to,
            @RequestParam(required=false) String intent, @RequestParam(required=false) String satisfaction,
            @RequestParam(required=false) String knowledgeHit, @RequestParam(required=false) String toolFailed,
            @RequestParam(required=false) String status, @RequestParam(required=false) String page,
            @RequestParam(required=false) String size) {
        var result = service.list(from, to, intent, satisfaction, knowledgeHit, toolFailed, status, page, size);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(new PageResponse(
                result.items().stream().map(ItemResponse::from).toList(), result.total(), result.page(), result.size())));
    }
    public record PageResponse(List<ItemResponse> items, long total, int page, int size) { }
    public record ItemResponse(String sessionNo, String status, boolean aiPaused, LocalDateTime lastMessageAt,
            String intent, String traceStatus, String satisfaction, Boolean knowledgeHit, Boolean toolFailed,
            String maskedSummary) {
        static ItemResponse from(SupportConversationPage.Item item) {
            // Summary is built from bounded status codes, never from title or untrusted conversation text.
            String summary = item.intent() + " / " + item.status() + " / " + item.satisfaction();
            return new ItemResponse(item.sessionNo(), item.status(), item.aiPaused(), item.lastMessageAt(),
                    item.intent(), item.traceStatus(), item.satisfaction(), item.knowledgeHit(), item.toolFailed(), summary);
        }
    }
}
