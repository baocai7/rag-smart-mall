package com.example.smartmall.trade.api;

import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.trade.application.CartAddResult;
import com.example.smartmall.trade.application.CartService;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping(ApiPaths.BASE + "/cart")
@PreAuthorize("hasRole('CUSTOMER') and hasAuthority('cart:manage-own')")
public class CartController {

    private final CartService cartService;
    private final CurrentPrincipalProvider currentPrincipalProvider;

    public CartController(
            CartService cartService,
            CurrentPrincipalProvider currentPrincipalProvider) {
        this.cartService = cartService;
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<CartResponse>> get() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                CartResponse.from(cartService.get())));
    }

    @PostMapping("/items")
    public ResponseEntity<ApiResponse<CartResponse>> add(
            @Valid @RequestBody AddCartItemRequest request) {
        CartAddResult result = cartService.add(
                currentUserId(), request.skuId(), request.quantity());
        ApiResponse<CartResponse> response = ApiResponse.ok(CartResponse.from(result.cart()));
        if (!result.created()) {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
        }
        return ResponseEntity.created(URI.create(ApiPaths.BASE + "/cart/items/"
                + Long.toUnsignedString(request.skuId())))
                .cacheControl(CacheControl.noStore())
                .body(response);
    }

    @PatchMapping("/items/{skuId}")
    public ResponseEntity<ApiResponse<CartResponse>> update(
            @PathVariable String skuId,
            @Valid @RequestBody UpdateCartItemRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                CartResponse.from(cartService.update(
                        currentUserId(), parseSkuId(skuId), request.quantity(), request.selected()))));
    }

    @DeleteMapping("/items/{skuId}")
    public ResponseEntity<ApiResponse<CartResponse>> delete(
            @PathVariable String skuId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                CartResponse.from(cartService.delete(currentUserId(), parseSkuId(skuId)))));
    }

    private long currentUserId() {
        CurrentPrincipal principal = currentPrincipalProvider.current()
                .orElseThrow(() -> new IllegalStateException(
                        "Authenticated principal is unavailable"));
        return principal.userId();
    }

    private long parseSkuId(String value) {
        try {
            long id = Long.parseUnsignedLong(value.trim());
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (RuntimeException exception) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "skuId must be a positive integer within the supported ID range.");
        }
    }
}
