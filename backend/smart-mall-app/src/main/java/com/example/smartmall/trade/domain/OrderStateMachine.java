package com.example.smartmall.trade.domain;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public final class OrderStateMachine {

    private static final Map<OrderStatus, Set<OrderStatus>> TRANSITIONS = transitions();

    private OrderStateMachine() {
    }

    public static boolean canTransition(OrderStatus from, OrderStatus to) {
        if (from == null || to == null) {
            return false;
        }
        return TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    public static boolean canTransition(String from, String to) {
        try {
            return canTransition(OrderStatus.valueOf(from), OrderStatus.valueOf(to));
        } catch (IllegalArgumentException | NullPointerException exception) {
            return false;
        }
    }

    public static Set<OrderStatus> allowedNext(OrderStatus from) {
        return TRANSITIONS.getOrDefault(from, Set.of());
    }

    private static Map<OrderStatus, Set<OrderStatus>> transitions() {
        EnumMap<OrderStatus, Set<OrderStatus>> result = new EnumMap<>(OrderStatus.class);
        result.put(OrderStatus.PENDING_PAYMENT,
                EnumSet.of(OrderStatus.PAID, OrderStatus.CANCELLED));
        result.put(OrderStatus.PAID,
                EnumSet.of(OrderStatus.PICKING, OrderStatus.SHIPPED, OrderStatus.AFTER_SALE));
        result.put(OrderStatus.PICKING, EnumSet.of(OrderStatus.SHIPPED));
        result.put(OrderStatus.SHIPPED,
                EnumSet.of(OrderStatus.COMPLETED, OrderStatus.AFTER_SALE));
        result.put(OrderStatus.AFTER_SALE,
                EnumSet.of(OrderStatus.COMPLETED, OrderStatus.CANCELLED));
        result.replaceAll((status, next) -> Set.copyOf(next));
        return Map.copyOf(result);
    }
}
