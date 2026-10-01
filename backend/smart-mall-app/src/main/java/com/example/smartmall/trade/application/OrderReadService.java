package com.example.smartmall.trade.application;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.trade.domain.OrderPage;
import com.example.smartmall.trade.domain.OrderRepository;
import com.example.smartmall.trade.domain.OrderStatus;
import com.example.smartmall.trade.domain.PlacedOrder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderReadService {

    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_PAGE = 10_000;
    private static final int MAX_SIZE = 200;

    private final OrderRepository orderRepository;

    public OrderReadService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @Transactional(readOnly = true)
    public OrderPage listOwned(long userId, String status, String page, String size) {
        return orderRepository.findOwnedPage(
                userId,
                parseStatus(status),
                parseBoundedInteger(page, "page", DEFAULT_PAGE, 0, MAX_PAGE),
                parseBoundedInteger(size, "size", DEFAULT_SIZE, 1, MAX_SIZE));
    }

    @Transactional(readOnly = true)
    public PlacedOrder getOwned(long userId, long orderId) {
        return orderRepository.findOwnedById(userId, orderId)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.RESOURCE_NOT_FOUND, "Order was not found."));
    }

    private OrderStatus parseStatus(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return OrderStatus.fromCode(value);
        } catch (IllegalArgumentException exception) {
            throw validation("status must be ALL or a supported order status.");
        }
    }

    private int parseBoundedInteger(
            String value,
            String field,
            int defaultValue,
            int minimum,
            int maximum) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            int number = Integer.parseInt(value.trim());
            if (number < minimum || number > maximum) {
                throw new NumberFormatException();
            }
            return number;
        } catch (NumberFormatException exception) {
            throw validation(field + " must be an integer between " + minimum + " and " + maximum + ".");
        }
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
