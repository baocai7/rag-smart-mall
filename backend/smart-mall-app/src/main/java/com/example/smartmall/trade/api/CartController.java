package com.example.smartmall.trade.api;

import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.trade.application.CartAddResult;
import com.example.smartmall.trade.application.CartService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.net.URI;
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
        return ResponseEntity.ok(ApiResponse.ok(CartResponse.from(
                cartService.get(currentUserId()))));
    }

    @PostMapping("/items")
    public ResponseEntity<ApiResponse<CartResponse>> add(
            @Valid @RequestBody AddCartItemRequest request) {
        CartAddResult result = cartService.add(
                currentUserId(), request.skuId(), request.quantity());
        ApiResponse<CartResponse> response = ApiResponse.ok(CartResponse.from(result.cart()));
        if (!result.created()) {
            return ResponseEntity.ok(response);
        }
        return ResponseEntity.created(URI.create(ApiPaths.BASE + "/cart/items/"
                + Long.toUnsignedString(request.skuId()))).body(response);
    }

    @PatchMapping("/items/{skuId}")
    public ResponseEntity<ApiResponse<CartResponse>> update(
            @PathVariable @Positive long skuId,
            @Valid @RequestBody UpdateCartItemRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(CartResponse.from(cartService.update(
                currentUserId(), skuId, request.quantity(), request.selected()))));
    }

    @DeleteMapping("/items/{skuId}")
    public ResponseEntity<ApiResponse<CartResponse>> delete(
            @PathVariable @Positive long skuId) {
        return ResponseEntity.ok(ApiResponse.ok(CartResponse.from(
                cartService.delete(currentUserId(), skuId))));
    }

    private long currentUserId() {
        CurrentPrincipal principal = currentPrincipalProvider.current()
                .orElseThrow(() -> new IllegalStateException(
                        "Authenticated principal is unavailable"));
        return principal.userId();
    }
}
