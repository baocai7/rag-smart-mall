package com.example.smartmall.search.api;

import com.example.smartmall.search.application.SearchAnalyticsQueryService;
import com.example.smartmall.search.application.SearchAnalyticsTrendService;
import com.example.smartmall.search.domain.SearchAnalyticsEntry;
import com.example.smartmall.search.domain.SearchAnalyticsPage;
import com.example.smartmall.search.domain.SearchAnalyticsTrendPoint;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.ADMIN + "/catalog/search-analytics")
public class AdminSearchAnalyticsController {
    private final SearchAnalyticsQueryService service;
    private final SearchAnalyticsTrendService trendService;

    public AdminSearchAnalyticsController(
            SearchAnalyticsQueryService service, SearchAnalyticsTrendService trendService) {
        this.service = service;
        this.trendService = trendService;
    }

    @GetMapping("/trends")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<List<SearchAnalyticsTrendPoint>>> dailyTrends(
            @RequestParam String from, @RequestParam String to) {
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                .body(ApiResponse.ok(trendService.daily(from, to)));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<SearchAnalyticsPageResponse>> list(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String queryFingerprint,
            @RequestParam(required = false) String outcome,
            @RequestParam(required = false) String mode,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                .body(ApiResponse.ok(SearchAnalyticsPageResponse.from(
                service.list(from, to, queryFingerprint, outcome, mode, page, size))));
    }

    public record SearchAnalyticsPageResponse(
            List<SearchAnalyticsEntryResponse> items, long total, int page, int size) {
        static SearchAnalyticsPageResponse from(SearchAnalyticsPage result) {
            return new SearchAnalyticsPageResponse(result.items().stream()
                    .map(SearchAnalyticsEntryResponse::from).toList(),
                    result.total(), result.page(), result.size());
        }
    }

    public record SearchAnalyticsEntryResponse(
            String id, String queryFingerprint, String outcome, String mode,
            long hitCount, long total, int latencyMs, String traceId, LocalDateTime createdAt) {
        static SearchAnalyticsEntryResponse from(SearchAnalyticsEntry entry) {
            return new SearchAnalyticsEntryResponse(Long.toUnsignedString(entry.id()),
                    entry.queryFingerprint(), entry.outcome(), entry.mode(), entry.hitCount(),
                    entry.total(), entry.latencyMs(), entry.traceId(), entry.createdAt());
        }
    }
}
