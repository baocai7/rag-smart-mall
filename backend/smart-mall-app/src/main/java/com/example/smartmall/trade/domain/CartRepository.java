package com.example.smartmall.trade.domain;

import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;

public interface CartRepository {

    boolean canAccessOwnCart(long actorId);

    boolean lockActiveUser(long userId);

    OptionalLong findActiveCartId(long userId);

    void createActiveCart(long cartId, long userId);

    Optional<CartSkuAvailability> findSkuAvailability(long skuId);

    OptionalInt lockItemQuantity(long cartId, long skuId);

    void createItem(long itemId, long cartId, long skuId, int quantity);

    void updateItemQuantity(long cartId, long skuId, int quantity);

    void updateItemSelection(long cartId, long skuId, boolean selected);

    void deleteItem(long cartId, long skuId);

    CartSnapshot findActiveCart(long userId);
}
