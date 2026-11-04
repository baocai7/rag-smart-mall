package com.example.smartmall.trade.api;

import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.trade.application.AfterSaleService;
import com.example.smartmall.trade.application.AfterSaleService.ReviewAfterSaleCommand;
import com.example.smartmall.trade.domain.AfterSaleRecord;
import com.example.smartmall.trade.domain.AfterSaleStatus;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/admin/after-sales")
public class AdminAfterSaleController {

    private final AfterSaleService afterSaleService;
    private final CurrentPrincipalProvider currentPrincipalProvider;

    public AdminAfterSaleController(
            AfterSaleService afterSaleService,
            CurrentPrincipalProvider currentPrincipalProvider) {
        this.afterSaleService = afterSaleService;
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('order:read-authorized', 'cs-conversation:read', 'shipment:manage', 'PLATFORM_ADMIN')")
    public ResponseEntity<ApiResponse<List<AfterSaleResponse>>> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        AfterSaleStatus filterStatus = null;
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            try {
                filterStatus = AfterSaleStatus.fromCode(status);
            } catch (IllegalArgumentException ex) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, ex.getMessage());
            }
        }
        List<AfterSaleRecord> records = afterSaleService.listAdmin(filterStatus, page, size);
        List<AfterSaleResponse> responses = records.stream().map(AfterSaleResponse::from).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(responses));
    }

    @GetMapping("/{afterSaleId}")
    @PreAuthorize("hasAnyAuthority('order:read-authorized', 'cs-conversation:read', 'shipment:manage', 'PLATFORM_ADMIN')")
    public ResponseEntity<ApiResponse<AfterSaleResponse>> detail(
            @PathVariable String afterSaleId) {
        long id = parseId(afterSaleId, "afterSaleId");
        AfterSaleRecord record = afterSaleService.getById(id);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(AfterSaleResponse.from(record)));
    }

    @PostMapping("/{afterSaleId}/review")
    @PreAuthorize("hasAnyAuthority('order:read-authorized', 'cs-conversation:takeover', 'shipment:manage', 'PLATFORM_ADMIN')")
    public ResponseEntity<ApiResponse<AfterSaleResponse>> review(
            @PathVariable String afterSaleId,
            @Valid @RequestBody ReviewAfterSaleRequest request) {
        long reviewerId = currentUserId();
        long id = parseId(afterSaleId, "afterSaleId");

        ReviewAfterSaleCommand command = new ReviewAfterSaleCommand(
                request.action(),
                request.approvedAmount(),
                request.resultText()
        );

        AfterSaleRecord record = afterSaleService.review(reviewerId, id, command);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(AfterSaleResponse.from(record)));
    }

    @PostMapping("/{afterSaleId}/receive")
    @PreAuthorize("hasAnyAuthority('inventory:manage', 'shipment:manage', 'PLATFORM_ADMIN')")
    public ResponseEntity<ApiResponse<AfterSaleResponse>> receiveReturn(
            @PathVariable String afterSaleId,
            @Valid @RequestBody ReceiveReturnRequest request) {
        long actorId = currentUserId();
        long id = parseId(afterSaleId, "afterSaleId");
        long warehouseId = parseId(request.warehouseId(), "warehouseId");

        AfterSaleRecord record = afterSaleService.receiveReturn(actorId, id, warehouseId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(AfterSaleResponse.from(record)));
    }

    private long parseId(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, fieldName + " is required.");
        }
        try {
            long parsed = Long.parseUnsignedLong(value.trim());
            if (parsed == 0) {
                throw new NumberFormatException("zero");
            }
            return parsed;
        } catch (NumberFormatException ex) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, fieldName + " must be a positive unsigned integer.");
        }
    }

    private long currentUserId() {
        CurrentPrincipal principal = currentPrincipalProvider.current()
                .orElseThrow(() -> new IllegalStateException("Authenticated principal is unavailable"));
        return principal.userId();
    }
}
