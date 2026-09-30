package com.example.smartmall.trade.application;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.trade.domain.CartLine;
import com.example.smartmall.trade.domain.CartRepository;
import com.example.smartmall.trade.domain.CheckoutAddressRevision;
import com.example.smartmall.trade.domain.CheckoutPreviewSnapshot;
import com.example.smartmall.trade.domain.CheckoutPreviewStore;
import com.example.smartmall.trade.domain.CheckoutPreviewTokenGenerator;
import com.example.smartmall.trade.domain.CheckoutRepository;
import com.example.smartmall.trade.infrastructure.CheckoutPreviewProperties;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class CheckoutPreviewService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final CartRepository cartRepository;
    private final CheckoutRepository checkoutRepository;
    private final CheckoutPreviewStore previewStore;
    private final CheckoutPreviewTokenGenerator tokenGenerator;
    private final CheckoutPreviewProperties properties;
    private final Clock clock;

    public CheckoutPreviewService(
            CartRepository cartRepository,
            CheckoutRepository checkoutRepository,
            CheckoutPreviewStore previewStore,
            CheckoutPreviewTokenGenerator tokenGenerator,
            CheckoutPreviewProperties properties,
            Clock clock) {
        this.cartRepository = cartRepository;
        this.checkoutRepository = checkoutRepository;
        this.previewStore = previewStore;
        this.tokenGenerator = tokenGenerator;
        this.properties = properties;
        this.clock = clock;
    }

    public CheckoutPreviewResult create(long userId, long addressId) {
        CheckoutAddressRevision address = checkoutRepository.findOwnedAddressRevision(userId, addressId)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.RESOURCE_NOT_FOUND, "Address was not found."));
        List<CartLine> selectedItems = cartRepository.findActiveCart(userId).items().stream()
                .filter(CartLine::selected)
                .toList();
        if (selectedItems.isEmpty()) {
            throw new ApiException(
                    ErrorCode.STATE_CONFLICT, "No cart items are selected for checkout.");
        }

        List<CheckoutPreviewResult.InvalidLine> invalidLines = selectedItems.stream()
                .filter(line -> !line.valid())
                .map(this::toInvalidLine)
                .toList();
        BigDecimal goodsAmount = selectedItems.stream()
                .filter(CartLine::valid)
                .map(line -> line.currentPrice().multiply(BigDecimal.valueOf(line.quantity())))
                .reduce(ZERO, BigDecimal::add);

        if (!invalidLines.isEmpty()) {
            return new CheckoutPreviewResult(
                    false, null, null, addressId, goodsAmount, ZERO, goodsAmount,
                    selectedItems, invalidLines);
        }

        Instant issuedAt = clock.instant();
        Instant expiresAt = issuedAt.plus(properties.ttl());
        String token = tokenGenerator.nextToken();
        CheckoutPreviewSnapshot snapshot = new CheckoutPreviewSnapshot(
                userId,
                addressId,
                address.updatedAt(),
                selectedItems.stream().map(CheckoutPreviewSnapshot.Item::from).toList(),
                goodsAmount,
                ZERO,
                goodsAmount,
                issuedAt,
                expiresAt);
        previewStore.save(token, snapshot, properties.ttl());
        return new CheckoutPreviewResult(
                true, token, expiresAt, addressId, goodsAmount, ZERO, goodsAmount,
                selectedItems, List.of());
    }

    public CheckoutPreviewSnapshot requireValid(long userId, String token) {
        if (token == null || token.isBlank()) {
            throw previewExpired();
        }
        CheckoutPreviewSnapshot snapshot = previewStore.find(token)
                .filter(value -> value.userId() == userId)
                .filter(value -> value.expiresAt().isAfter(clock.instant()))
                .orElseThrow(this::previewExpired);
        return snapshot;
    }

    private CheckoutPreviewResult.InvalidLine toInvalidLine(CartLine line) {
        String message = switch (line.validity()) {
            case PRODUCT_OFF_SALE -> "Product is no longer on sale.";
            case SKU_DISABLED -> "SKU is no longer available.";
            case OUT_OF_STOCK -> "SKU is out of stock.";
            case INSUFFICIENT_STOCK -> "Selected quantity exceeds available stock.";
            case VALID -> throw new IllegalArgumentException("A valid line is not a conflict");
        };
        return new CheckoutPreviewResult.InvalidLine(
                line.skuId(), line.validity().name(), message);
    }

    private ApiException previewExpired() {
        return new ApiException(
                ErrorCode.STATE_CONFLICT,
                "Checkout preview is missing, expired, or does not belong to the current user.");
    }
}
