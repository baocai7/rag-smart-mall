package com.example.smartmall.search.api;

import com.example.smartmall.search.application.PublicProductSearchCriteria;
import com.example.smartmall.search.application.PublicProductSearchService;
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiErrorResponse;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.error.RateLimitException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping(ApiPaths.BASE + "/search/products")
public class PublicProductSearchController {
    private final PublicProductSearchService service;

    public PublicProductSearchController(PublicProductSearchService service) { this.service = service; }

    @GetMapping
    public ResponseEntity<ApiResponse<PublicProductSearchResponse>> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String categoryId,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String minPrice,
            @RequestParam(required = false) String maxPrice,
            @RequestParam(required = false) String onSaleOnly,
            @RequestParam(required = false) String onlyInStock,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size,
            @RequestParam(required = false) String mode,
            HttpServletRequest request) {
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(ApiResponse.ok(PublicProductSearchResponse.from(service.search(
                        new PublicProductSearchCriteria(q, categoryId, brand, minPrice, maxPrice, onSaleOnly,
                                onlyInStock, sort, page, size, mode), request.getRemoteAddr()))));
    }

    @ExceptionHandler(ProductSearchUnavailableException.class)
    public ResponseEntity<ApiErrorResponse> unavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).header(HttpHeaders.RETRY_AFTER, "5")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(ApiErrorResponse.of(ErrorCode.DEPENDENCY_UNAVAILABLE,
                        "搜索暂不可用，请稍后重试或通过分类浏览商品。"));
    }

    @ExceptionHandler(RateLimitException.class)
    public ResponseEntity<ApiErrorResponse> rateLimited(RateLimitException exception) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(exception.retryAfterSeconds()))
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(ApiErrorResponse.of(ErrorCode.RATE_LIMITED, "搜索请求过于频繁，请稍后重试。"));
    }
}
