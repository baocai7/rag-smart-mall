package com.example.smartmall.trade.api;

import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.trade.application.AfterSaleService;
import com.example.smartmall.trade.application.AfterSaleService.ApplyAfterSaleCommand;
import com.example.smartmall.trade.application.AfterSaleService.ApplyItemCommand;
import com.example.smartmall.trade.domain.AfterSaleRecord;
import com.example.smartmall.trade.domain.AfterSaleType;
import jakarta.validation.Valid;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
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
@RequestMapping(ApiPaths.BASE)
public class AfterSaleController {

    private final AfterSaleService afterSaleService;
    private final CurrentPrincipalProvider currentPrincipalProvider;

    public AfterSaleController(
            AfterSaleService afterSaleService,
            CurrentPrincipalProvider currentPrincipalProvider) {
        this.afterSaleService = afterSaleService;
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    @PostMapping("/orders/{orderId}/after-sales")
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('after-sale:create-own')")
    public ResponseEntity<ApiResponse<AfterSaleResponse>> apply(
            @PathVariable String orderId,
            @Valid @RequestBody ApplyAfterSaleRequest request) {
        long userId = currentUserId();
        long parsedOrderId = parseUnsignedLong(orderId, "orderId");

        AfterSaleType type;
        try {
            type = AfterSaleType.fromCode(request.type());
        } catch (IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, ex.getMessage());
        }

        List<ApplyItemCommand> items = new ArrayList<>();
        for (ApplyAfterSaleRequest.ItemRequest itemReq : request.items()) {
            long orderItemId = parseUnsignedLong(itemReq.orderItemId(), "orderItemId");
            items.add(new ApplyItemCommand(orderItemId, itemReq.quantity()));
        }

        List<Long> fileIds = null;
        if (request.fileIds() != null) {
            fileIds = request.fileIds().stream()
                    .map(fid -> parseUnsignedLong(fid, "fileId"))
                    .toList();
        }

        ApplyAfterSaleCommand command = new ApplyAfterSaleCommand(
                parsedOrderId,
                type,
                request.reason(),
                request.description(),
                items,
                fileIds
        );

        AfterSaleRecord record = afterSaleService.apply(userId, command);
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(AfterSaleResponse.from(record)));
    }

    @GetMapping("/orders/{orderId}/after-sales")
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:read-own')")
    public ResponseEntity<ApiResponse<List<AfterSaleResponse>>> listByOrder(
            @PathVariable String orderId) {
        long userId = currentUserId();
        long parsedOrderId = parseUnsignedLong(orderId, "orderId");

        List<AfterSaleRecord> records = afterSaleService.listByOrder(userId, parsedOrderId);
        List<AfterSaleResponse> responses = records.stream()
                .map(AfterSaleResponse::from)
                .toList();

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(responses));
    }

    @GetMapping("/after-sales/{afterSaleId}")
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:read-own')")
    public ResponseEntity<ApiResponse<AfterSaleResponse>> detail(
            @PathVariable String afterSaleId) {
        long userId = currentUserId();
        long parsedAfterSaleId = parseUnsignedLong(afterSaleId, "afterSaleId");

        AfterSaleRecord record = afterSaleService.getOwned(userId, parsedAfterSaleId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(AfterSaleResponse.from(record)));
    }

    @GetMapping("/after-sales")
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:read-own')")
    public ResponseEntity<ApiResponse<List<AfterSaleResponse>>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        long userId = currentUserId();
        List<AfterSaleRecord> records = afterSaleService.listOwned(userId, page, size);
        List<AfterSaleResponse> responses = records.stream()
                .map(AfterSaleResponse::from)
                .toList();

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(responses));
    }

    private long parseUnsignedLong(String value, String fieldName) {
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
