package com.example.smartmall.trade.api;

import com.example.smartmall.auth.application.UserAddressService;
import com.example.smartmall.shared.api.ApiHeaders;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.trade.application.OrderCreateResult;
import com.example.smartmall.trade.application.OrderCreateService;
import com.example.smartmall.trade.domain.OrderAddressCiphers;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/orders")
@PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:create')")
public class OrderController {

    private final OrderCreateService orderCreateService;
    private final UserAddressService userAddressService;
    private final CurrentPrincipalProvider currentPrincipalProvider;

    public OrderController(
            OrderCreateService orderCreateService,
            UserAddressService userAddressService,
            CurrentPrincipalProvider currentPrincipalProvider) {
        this.orderCreateService = orderCreateService;
        this.userAddressService = userAddressService;
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<OrderResponse>> create(
            @RequestHeader(value = ApiHeaders.IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request) {
        long userId = currentUserId();
        long addressId = parseAddressId(request.addressId());
        OrderCreateResult result = orderCreateService.create(
                userId,
                idempotencyKey,
                request.previewToken(),
                addressId,
                request.remark());

        OrderAddressCiphers ciphers = result.order().addressCiphers();
        UserAddressService.OwnedAddressPlaintext addressPlaintext =
                userAddressService.revealAddressSnapshot(
                        ciphers.receiverCipher(),
                        ciphers.phoneCipher(),
                        ciphers.detailCipher(),
                        ciphers.provinceCode(),
                        ciphers.cityCode(),
                        ciphers.districtCode());

        OrderResponse body = OrderResponse.from(result.order(), addressPlaintext);
        ResponseEntity.BodyBuilder builder = result.replayed()
                ? ResponseEntity.ok()
                : ResponseEntity.status(HttpStatus.CREATED);
        if (result.replayed()) {
            builder.header(ApiHeaders.IDEMPOTENT_REPLAYED, "true");
        }
        return builder.body(ApiResponse.ok(body));
    }

    private long parseAddressId(String value) {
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
