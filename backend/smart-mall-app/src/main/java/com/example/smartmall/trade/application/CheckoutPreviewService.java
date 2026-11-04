package com.example.smartmall.trade.application;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.trade.domain.CartLine;
import com.example.smartmall.trade.domain.CartRepository;
import com.example.smartmall.trade.domain.CartSnapshot;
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
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CheckoutPreviewService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final CartRepository cartRepository;
    private final CheckoutRepository checkoutRepository;
    private final CheckoutPreviewStore previewStore;
    private final CheckoutPreviewTokenGenerator tokenGenerator;
    private final CheckoutPreviewProperties properties;
    private final Clock clock;
    private final CurrentPrincipalProvider principals;

    public CheckoutPreviewService(
            CartRepository cartRepository,
            CheckoutRepository checkoutRepository,
            CheckoutPreviewStore previewStore,
            CheckoutPreviewTokenGenerator tokenGenerator,
            CheckoutPreviewProperties properties,
            Clock clock,
            CurrentPrincipalProvider principals) {
        this.cartRepository = cartRepository;
        this.checkoutRepository = checkoutRepository;
        this.previewStore = previewStore;
        this.tokenGenerator = tokenGenerator;
        this.properties = properties;
        this.clock = clock;
        this.principals = principals;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    public CheckoutPreviewResult create(long userId, long addressId) {
        try {
            long actor = authorize();
            if (actor != userId) {
                throw denied();
            }
            CheckoutAddressRevision address = checkoutRepository
                    .findOwnedAddressRevision(actor, addressId)
                    .orElse(null);
            if (address == null) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Address was not found.");
            }
            CartSnapshot cart = cartRepository.findActiveCart(actor);
            List<CartLine> selectedItems = cart.items().stream()
                    .filter(CartLine::selected)
                    .toList();
            if (selectedItems.isEmpty()) {
                recheck(actor);
                throw new ApiException(
                        ErrorCode.STATE_CONFLICT, "No cart items are selected for checkout.");
            }
            recheck(actor);
            return completePreview(actor, addressId, address, selectedItems);
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    private CheckoutPreviewResult completePreview(
            long actor,
            long addressId,
            CheckoutAddressRevision address,
            List<CartLine> selectedItems) {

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
                actor,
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

    private long authorize() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        try {
            if (!checkoutRepository.canCreateOwnOrder(actor)) {
                throw denied();
            }
            return actor;
        } catch (DataAccessException exception) {
            throw unavailable();
        }
    }

    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current customer order permission is required.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Checkout preview is currently unavailable.");
    }
}
