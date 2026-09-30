package com.example.smartmall.trade.domain;

import java.util.Optional;

public interface CheckoutRepository {

    Optional<CheckoutAddressRevision> findOwnedAddressRevision(long userId, long addressId);
}
