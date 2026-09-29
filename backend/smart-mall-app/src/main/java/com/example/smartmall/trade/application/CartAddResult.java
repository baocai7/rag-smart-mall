package com.example.smartmall.trade.application;

import com.example.smartmall.trade.domain.CartSnapshot;

public record CartAddResult(CartSnapshot cart, boolean created) {
}
