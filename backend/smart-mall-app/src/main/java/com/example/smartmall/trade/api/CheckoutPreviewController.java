package com.example.smartmall.trade.api;

import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.trade.application.CheckoutPreviewService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/checkout-previews")
@PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:create')")
public class CheckoutPreviewController {

    private final CheckoutPreviewService service;
    private final CurrentPrincipalProvider currentPrincipalProvider;

    public CheckoutPreviewController(
            CheckoutPreviewService service,
            CurrentPrincipalProvider currentPrincipalProvider) {
        this.service = service;
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<CheckoutPreviewResponse>> create(
            @Valid @RequestBody CreateCheckoutPreviewRequest request) {
        long addressId = parseId(request.addressId());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                CheckoutPreviewResponse.from(service.create(currentUserId(), addressId))));
    }

    private long parseId(String value) {
        try {
            long id = Long.parseUnsignedLong(value);
            if (id == 0) {
                throw new NumberFormatException("zero");
            }
            return id;
        } catch (NumberFormatException exception) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    "addressId must be a positive unsigned integer.");
        }
    }

    private long currentUserId() {
        CurrentPrincipal principal = currentPrincipalProvider.current()
                .orElseThrow(() -> new IllegalStateException(
                        "Authenticated principal is unavailable"));
        return principal.userId();
    }
}
