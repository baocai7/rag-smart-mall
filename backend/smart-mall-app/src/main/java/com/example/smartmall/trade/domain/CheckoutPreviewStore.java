package com.example.smartmall.trade.domain;

import java.time.Duration;
import java.util.Optional;

public interface CheckoutPreviewStore {

    void save(String token, CheckoutPreviewSnapshot snapshot, Duration ttl);

    Optional<CheckoutPreviewSnapshot> find(String token);

    void delete(String token);
}
