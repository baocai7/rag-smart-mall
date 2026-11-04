package com.example.smartmall.search.api;

import com.example.smartmall.search.application.ProductIndexJobQueryService;
import com.example.smartmall.search.domain.ProductIndexFailure;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.ADMIN + "/catalog/index-jobs")
public class AdminProductIndexJobController {

    private final ProductIndexJobQueryService service;

    public AdminProductIndexJobController(ProductIndexJobQueryService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('index-job:manage')")
    public ResponseEntity<ApiResponse<ProductIndexJobPageResponse>> list(
            @RequestParam(required = false) String productId,
            @RequestParam(required = false) String jobType,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String stage,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore()).body(ApiResponse.ok(ProductIndexJobPageResponse.from(
                service.list(productId, jobType, status, stage, page, size))));
    }

    @GetMapping("/{jobId}")
    @PreAuthorize("hasAuthority('index-job:manage')")
    public ResponseEntity<ApiResponse<ProductIndexJobResponse>> detail(
            @PathVariable String jobId) {
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore()).body(ApiResponse.ok(ProductIndexJobResponse.from(service.detail(jobId))));
    }

    @PostMapping("/{jobId}/retry")
    @PreAuthorize("hasAuthority('index-job:manage')")
    public ResponseEntity<ApiResponse<ProductIndexJobRetryResponse>> retry(
            @PathVariable String jobId) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).cacheControl(org.springframework.http.CacheControl.noStore()).body(ApiResponse.ok(
                ProductIndexJobRetryResponse.from(service.retry(jobId))));
    }

    public record ProductIndexJobPageResponse(
            List<ProductIndexJobResponse> items,
            long total,
            int page,
            int size) {

        static ProductIndexJobPageResponse from(
                com.example.smartmall.search.domain.ProductIndexJobPage page) {
            return new ProductIndexJobPageResponse(
                    page.items().stream().map(ProductIndexJobResponse::from).toList(),
                    page.total(), page.page(), page.size());
        }
    }

    public record ProductIndexJobResponse(
            String id,
            String jobNo,
            String jobType,
            String productId,
            String outboxEventId,
            String stage,
            String status,
            int progressPercent,
            int retryCount,
            int maxRetry,
            String targetVersion,
            String errorCode,
            String errorMessage,
            LocalDateTime startedAt,
            LocalDateTime finishedAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt) {

        static ProductIndexJobResponse from(
                com.example.smartmall.search.domain.ProductIndexJobSummary job) {
            return new ProductIndexJobResponse(
                    Long.toUnsignedString(job.id()),
                    job.jobNo(),
                    job.jobType(),
                    Long.toUnsignedString(job.productId()),
                    job.outboxEventId() == null ? null : Long.toUnsignedString(job.outboxEventId()),
                    job.stage(),
                    job.status(),
                    job.progressPercent(),
                    job.retryCount(),
                    job.maxRetry(),
                    job.targetVersion() == null ? null : Long.toUnsignedString(job.targetVersion()),
                    safeErrorCode(job.errorCode()),
                    safeErrorMessage(job.errorCode()),
                    job.startedAt(),
                    job.finishedAt(),
                    job.createdAt(),
                    job.updatedAt());
        }

        private static String safeErrorCode(String errorCode) {
            if (errorCode == null) {
                return null;
            }
            try {
                return ProductIndexFailure.valueOf(errorCode).name();
            } catch (IllegalArgumentException exception) {
                return "INDEXING_FAILED";
            }
        }

        private static String safeErrorMessage(String errorCode) {
            if (errorCode == null) {
                return null;
            }
            try {
                return switch (ProductIndexFailure.valueOf(errorCode)) {
                    case EMBEDDING_UNAVAILABLE -> "Embedding service is currently unavailable.";
                    case INDEX_UNAVAILABLE -> "Search index service is currently unavailable.";
                    case MODEL_QUOTA_EXHAUSTED -> "Embedding provider quota is exhausted.";
                    case MODEL_DAILY_CALL_LIMIT -> "The daily model call limit has been reached.";
                    case WORKER_TIMEOUT -> "The product index worker exceeded its time limit.";
                    case EMBEDDING_DIMENSION_MISMATCH -> "Embedding dimensions do not match the index.";
                    case INVALID_PRODUCT_DOCUMENT -> "Product index document is invalid.";
                    case LEASE_EXPIRED -> "The product index worker lease expired.";
                };
            } catch (IllegalArgumentException exception) {
                return "Product indexing failed. Contact an administrator.";
            }
        }
    }

    public record ProductIndexJobRetryResponse(
            String jobId,
            String status,
            LocalDateTime nextRetryAt) {

        static ProductIndexJobRetryResponse from(
                com.example.smartmall.search.domain.ProductIndexJobRetryResult result) {
            return new ProductIndexJobRetryResponse(
                    Long.toUnsignedString(result.jobId()), result.status(), result.nextRetryAt());
        }
    }
}
