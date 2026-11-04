package com.example.smartmall.trade.application;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.trade.domain.CartRepository;
import com.example.smartmall.trade.domain.CartSkuAvailability;
import com.example.smartmall.trade.domain.CartSnapshot;
import com.example.smartmall.trade.domain.TradeIdGenerator;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CartService {

    private static final int MAX_QUANTITY = 99;

    private final CartRepository repository;
    private final TradeIdGenerator idGenerator;
    private final CurrentPrincipalProvider principals;

    public CartService(
            CartRepository repository,
            TradeIdGenerator idGenerator,
            CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.idGenerator = idGenerator;
        this.principals = principals;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    public CartSnapshot get() {
        try {
            long actor = authorize();
            CartSnapshot snapshot = repository.findActiveCart(actor);
            recheck(actor);
            return snapshot;
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    public CartAddResult add(long userId, long skuId, int quantity) {
        try {
            long actor = authorize();
            if (actor != userId) {
                throw denied();
            }
            if (!repository.lockActiveUser(actor)) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "User account was not found.");
            }

            CartSkuAvailability availability = repository.findSkuAvailability(skuId).orElse(null);
            if (availability == null) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "SKU was not found.");
            }
            if (!availability.sellable()) {
                recheck(actor);
                throw conflict("SKU is not currently sellable.");
            }

            OptionalLong existingCartId = repository.findActiveCartId(actor);
            long cartId;
            if (existingCartId.isPresent()) {
                cartId = existingCartId.getAsLong();
            } else {
                cartId = idGenerator.nextId();
                repository.createActiveCart(cartId, actor);
            }

            OptionalInt existingQuantity = repository.lockItemQuantity(cartId, skuId);
            int updatedQuantity = existingQuantity.orElse(0) + quantity;
            if (updatedQuantity > MAX_QUANTITY) {
                recheck(actor);
                throw new ApiException(
                        ErrorCode.BUSINESS_RULE_VIOLATION,
                        "Cart item quantity must not exceed 99.");
            }
            if (availability.availableQuantity() < updatedQuantity) {
                recheck(actor);
                throw conflict("Requested quantity exceeds currently available stock.");
            }

            if (existingQuantity.isPresent()) {
                repository.updateItemQuantity(cartId, skuId, updatedQuantity);
            } else {
                repository.createItem(idGenerator.nextId(), cartId, skuId, quantity);
            }
            recheck(actor);
            return new CartAddResult(repository.findActiveCart(actor), existingQuantity.isEmpty());
        } catch (DataAccessException | TransactionException exception) {
            throw writeUnavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    public CartSnapshot update(
            long userId,
            long skuId,
            Integer quantity,
            Boolean selected) {
        try {
            long actor = authorize();
            if (actor != userId) {
                throw denied();
            }
            if (!repository.lockActiveUser(actor)) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "User account was not found.");
            }
            OptionalLong existingCartId = repository.findActiveCartId(actor);
            if (existingCartId.isEmpty()) {
                recheck(actor);
                throw cartItemNotFound();
            }
            long cartId = existingCartId.getAsLong();
            OptionalInt lockedQuantity = repository.lockItemQuantity(cartId, skuId);
            if (lockedQuantity.isEmpty()) {
                recheck(actor);
                throw cartItemNotFound();
            }
            int currentQuantity = lockedQuantity.getAsInt();
            if (quantity != null || Boolean.TRUE.equals(selected)) {
                CartSkuAvailability availability = repository.findSkuAvailability(skuId).orElse(null);
                if (availability == null) {
                    recheck(actor);
                    throw cartItemNotFound();
                }
                if (!availability.sellable()) {
                    recheck(actor);
                    throw conflict("SKU is not currently sellable.");
                }
                int requested = quantity == null ? currentQuantity : quantity;
                if (availability.availableQuantity() < requested) {
                    recheck(actor);
                    throw conflict("Requested quantity exceeds currently available stock.");
                }
            }
            if (quantity != null && quantity != currentQuantity) {
                repository.updateItemQuantity(cartId, skuId, quantity);
            }
            if (selected != null) {
                repository.updateItemSelection(cartId, skuId, selected);
            }
            recheck(actor);
            return repository.findActiveCart(actor);
        } catch (DataAccessException | TransactionException exception) {
            throw writeUnavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    public CartSnapshot delete(long userId, long skuId) {
        try {
            long actor = authorize();
            if (actor != userId) {
                throw denied();
            }
            if (!repository.lockActiveUser(actor)) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "User account was not found.");
            }
            OptionalLong existingCartId = repository.findActiveCartId(actor);
            if (existingCartId.isEmpty()) {
                recheck(actor);
                throw cartItemNotFound();
            }
            long cartId = existingCartId.getAsLong();
            if (repository.lockItemQuantity(cartId, skuId).isEmpty()) {
                recheck(actor);
                throw cartItemNotFound();
            }
            repository.deleteItem(cartId, skuId);
            recheck(actor);
            return repository.findActiveCart(actor);
        } catch (DataAccessException | TransactionException exception) {
            throw writeUnavailable();
        }
    }

    private ApiException cartItemNotFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Cart item was not found.");
    }

    private long authorize() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        try {
            if (!repository.canAccessOwnCart(actor)) {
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
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current customer cart permission is required.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Cart is currently unavailable.");
    }

    private ApiException writeUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Cart write is currently unavailable.");
    }

    private ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
