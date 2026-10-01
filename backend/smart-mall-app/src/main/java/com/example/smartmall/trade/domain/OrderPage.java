package com.example.smartmall.trade.domain;

import java.util.List;

public record OrderPage(
        List<OrderSummary> items,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    public OrderPage {
        items = List.copyOf(items);
    }
}
