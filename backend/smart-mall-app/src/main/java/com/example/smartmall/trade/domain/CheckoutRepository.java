package com.example.smartmall.trade.domain;

import java.util.Optional;

public interface CheckoutRepository {

    boolean canCreateOwnOrder(long actorId);

    Optional<CheckoutAddressRevision> findOwnedAddressRevision(long userId, long addressId);
}
