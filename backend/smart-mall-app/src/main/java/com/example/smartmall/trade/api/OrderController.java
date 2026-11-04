package com.example.smartmall.trade.api;

import com.example.smartmall.auth.application.UserAddressService;
import com.example.smartmall.fulfillment.application.ShipmentTimelineService;
import com.example.smartmall.shared.api.ApiHeaders;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.trade.application.OrderCreateResult;
import com.example.smartmall.trade.application.OrderCreateService;
import com.example.smartmall.trade.application.OrderActionResult;
import com.example.smartmall.trade.application.OrderLifecycleService;
import com.example.smartmall.trade.application.OrderReadService;
import com.example.smartmall.trade.domain.OrderAddressCiphers;
import com.example.smartmall.trade.domain.PlacedOrder;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/orders")
public class OrderController {

    private final OrderCreateService orderCreateService;
    private final OrderLifecycleService orderLifecycleService;
    private final OrderReadService orderReadService;
    private final UserAddressService userAddressService;
    private final CurrentPrincipalProvider currentPrincipalProvider;
    private final ShipmentTimelineService shipmentTimelineService;

    public OrderController(
            OrderCreateService orderCreateService,
            OrderLifecycleService orderLifecycleService,
            OrderReadService orderReadService,
            UserAddressService userAddressService,
            CurrentPrincipalProvider currentPrincipalProvider,
            ShipmentTimelineService shipmentTimelineService) {
        this.orderCreateService = orderCreateService;
        this.orderLifecycleService = orderLifecycleService;
        this.orderReadService = orderReadService;
        this.userAddressService = userAddressService;
        this.currentPrincipalProvider = currentPrincipalProvider;
        this.shipmentTimelineService = shipmentTimelineService;
    }

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:create')")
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

        OrderResponse body = OrderResponse.from(result.order(), addressPlaintext, null);
        ResponseEntity.BodyBuilder builder = result.replayed()
                ? ResponseEntity.ok()
                : ResponseEntity.status(HttpStatus.CREATED);
        if (result.replayed()) {
            builder.header(ApiHeaders.IDEMPOTENT_REPLAYED, "true");
        }
        return builder.cacheControl(CacheControl.noStore()).body(ApiResponse.ok(body));
    }

    @GetMapping
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:read-own')")
    public ResponseEntity<ApiResponse<OrderPageResponse>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                OrderPageResponse.from(orderReadService.listOwned(currentUserId(), status, page, size))));
    }

    @GetMapping("/{orderId}")
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:read-own')")
    public ResponseEntity<ApiResponse<OrderResponse>> detail(
            @PathVariable String orderId) {
        PlacedOrder order = orderReadService.getOwned(currentUserId(), parseOrderId(orderId));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                OrderResponse.from(
                        order,
                        addressSnapshot(order),
                        shipmentTimelineService.findLatestForOrder(order.id()))));
    }

    @PostMapping("/{orderId}/cancel")
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:cancel-own')")
    public ResponseEntity<ApiResponse<OrderActionResponse>> cancel(
            @PathVariable String orderId,
            @Valid @RequestBody(required = false) CancelOrderRequest request) {
        OrderActionResult result = orderLifecycleService.cancelOwned(
                currentUserId(),
                parseOrderId(orderId),
                request == null ? null : request.reason());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(ApiHeaders.IDEMPOTENT_REPLAYED, Boolean.toString(result.replayed()))
                .body(ApiResponse.ok(OrderActionResponse.from(result)));
    }

    @PostMapping("/{orderId}/confirm")
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:confirm-own')")
    public ResponseEntity<ApiResponse<OrderActionResponse>> confirm(
            @PathVariable String orderId) {
        OrderActionResult result = orderLifecycleService.confirmOwned(
                currentUserId(), parseOrderId(orderId));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(ApiHeaders.IDEMPOTENT_REPLAYED, Boolean.toString(result.replayed()))
                .body(ApiResponse.ok(OrderActionResponse.from(result)));
    }

    private ResponseEntity<ApiResponse<OrderActionResponse>> actionResponse(
            OrderActionResult result) {
        return ResponseEntity.ok()
                .header(ApiHeaders.IDEMPOTENT_REPLAYED, Boolean.toString(result.replayed()))
                .body(ApiResponse.ok(OrderActionResponse.from(result)));
    }

    private UserAddressService.OwnedAddressPlaintext addressSnapshot(
            PlacedOrder order) {
        OrderAddressCiphers ciphers = order.addressCiphers();
        return userAddressService.revealAddressSnapshot(
                ciphers.receiverCipher(),
                ciphers.phoneCipher(),
                ciphers.detailCipher(),
                ciphers.provinceCode(),
                ciphers.cityCode(),
                ciphers.districtCode());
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
                        "Authenticated principal is unavailable"));
        return principal.userId();
    }
}
