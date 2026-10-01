package com.example.smartmall.trade.api;

import com.example.smartmall.trade.domain.OrderPage;
import java.util.List;

public record OrderPageResponse(
        List<OrderSummaryResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    static OrderPageResponse from(OrderPage page) {
        return new OrderPageResponse(
                page.items().stream().map(OrderSummaryResponse::from).toList(),
                page.page(),
                page.size(),
                page.totalElements(),
                page.totalPages());
    }
}
