package com.example.smartmall.trade.domain;

import java.util.List;

public record CartSnapshot(List<CartLine> items) {

    public CartSnapshot {
        items = items == null ? List.of() : List.copyOf(items);
    }

    public static CartSnapshot empty() {
        return new CartSnapshot(List.of());
    }
}
