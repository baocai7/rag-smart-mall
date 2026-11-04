package com.example.smartmall.trade.api;

import com.example.smartmall.shared.api.ApiHeaders;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.trade.application.PaymentResult;
import com.example.smartmall.trade.application.PaymentService;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE)
public class PaymentController {

    private final PaymentService paymentService;
    private final CurrentPrincipalProvider currentPrincipalProvider;

    public PaymentController(
            PaymentService paymentService,
            CurrentPrincipalProvider currentPrincipalProvider) {
        this.paymentService = paymentService;
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    @PostMapping("/payments/mock-pay")
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:pay-own')")
    public ResponseEntity<ApiResponse<PaymentResponse>> pay(
            @RequestHeader(value = ApiHeaders.IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @Valid @RequestBody MockPaymentRequest request) {
        long orderId = parseOrderId(request.orderId());
        PaymentResult result = paymentService.pay(
                currentUserId(), idempotencyKey, orderId, request.result());
        ResponseEntity.BodyBuilder response = ResponseEntity
                .status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .header(ApiHeaders.IDEMPOTENT_REPLAYED, Boolean.toString(result.replayed()));
        if (!result.replayed()) {
            response.location(URI.create(ApiPaths.BASE + "/orders/"
                    + Long.toUnsignedString(orderId) + "/payment"));
        }
        return response.body(ApiResponse.ok(PaymentResponse.from(result.payment())));
    }

    @GetMapping("/orders/{orderId}/payment")
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:read-own')")
    public ResponseEntity<ApiResponse<PaymentResponse>> latest(
            @PathVariable String orderId) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(PaymentResponse.from(
                        paymentService.getLatestOwned(currentUserId(), parseOrderId(orderId)))));
    }

    private long parseOrderId(String value) {
        try {
            long id = Long.parseUnsignedLong(value);
            if (id == 0) {
                throw new NumberFormatException("zero");
            }
            return id;
        } catch (NumberFormatException exception) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    "orderId must be a positive unsigned integer.");
        }
    }

    private long currentUserId() {
        CurrentPrincipal principal = currentPrincipalProvider.current()
                .orElseThrow(() -> new IllegalStateException(
                        "Authenticated principal was not available."));
        return principal.userId();
    }
}
