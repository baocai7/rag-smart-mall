package com.example.smartmall.trade.application;

import com.example.smartmall.trade.domain.PlacedOrder;

public record OrderCreateResult(PlacedOrder order, boolean replayed) {
}
