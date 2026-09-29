package com.example.smartmall.trade.application;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.trade.domain.CartRepository;
import com.example.smartmall.trade.domain.CartSkuAvailability;
import com.example.smartmall.trade.domain.CartSnapshot;
import com.example.smartmall.trade.domain.TradeIdGenerator;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CartService {

    private static final int MAX_QUANTITY = 99;

    private final CartRepository repository;
    private final TradeIdGenerator idGenerator;

    public CartService(CartRepository repository, TradeIdGenerator idGenerator) {
        this.repository = repository;
        this.idGenerator = idGenerator;
    }

    @Transactional(readOnly = true)
    public CartSnapshot get(long userId) {
        return repository.findActiveCart(userId);
    }

    @Transactional
    public CartAddResult add(long userId, long skuId, int quantity) {
        if (!repository.lockActiveUser(userId)) {
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "User account was not found.");
        }

        CartSkuAvailability availability = repository.findSkuAvailability(skuId)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.RESOURCE_NOT_FOUND, "SKU was not found."));
        if (!availability.sellable()) {
            throw conflict("SKU is not currently sellable.");
        }

        OptionalLong existingCartId = repository.findActiveCartId(userId);
        long cartId;
        if (existingCartId.isPresent()) {
            cartId = existingCartId.getAsLong();
        } else {
            cartId = idGenerator.nextId();
            repository.createActiveCart(cartId, userId);
        }

        OptionalInt existingQuantity = repository.lockItemQuantity(cartId, skuId);
        int updatedQuantity = existingQuantity.orElse(0) + quantity;
        if (updatedQuantity > MAX_QUANTITY) {
            throw new ApiException(
                    ErrorCode.BUSINESS_RULE_VIOLATION,
                    "Cart item quantity must not exceed 99.");
        }
        if (availability.availableQuantity() < updatedQuantity) {
            throw conflict("Requested quantity exceeds currently available stock.");
        }

        if (existingQuantity.isPresent()) {
            repository.updateItemQuantity(cartId, skuId, updatedQuantity);
        } else {
            repository.createItem(idGenerator.nextId(), cartId, skuId, quantity);
        }
        return new CartAddResult(repository.findActiveCart(userId), existingQuantity.isEmpty());
    }

    private ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
