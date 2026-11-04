package com.example.smartmall.trade.application;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.trade.domain.OrderPage;
import com.example.smartmall.trade.domain.OrderRepository;
import com.example.smartmall.trade.domain.OrderStatus;
import com.example.smartmall.trade.domain.PlacedOrder;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderReadService {

    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_PAGE = 10_000;
    private static final int MAX_SIZE = 200;

    private final OrderRepository orderRepository;
    private final CurrentPrincipalProvider principals;

    public OrderReadService(OrderRepository orderRepository, CurrentPrincipalProvider principals) {
        this.orderRepository = orderRepository;
        this.principals = principals;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    public OrderPage listOwned(long userId, String status, String page, String size) {
        OrderStatus parsedStatus = parseStatus(status);
        int pageNumber = parseBoundedInteger(page, "page", DEFAULT_PAGE, 0, MAX_PAGE);
        int pageSize = parseBoundedInteger(size, "size", DEFAULT_SIZE, 1, MAX_SIZE);
        try {
            long actor = authorize();
            if (actor != userId) {
                throw denied();
            }
            OrderPage result = orderRepository.findOwnedPage(actor, parsedStatus, pageNumber, pageSize);
            recheck(actor);
            return result;
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    public PlacedOrder getOwned(long userId, long orderId) {
        try {
            long actor = authorize();
            if (actor != userId) {
                throw denied();
            }
            PlacedOrder order = orderRepository.findOwnedById(actor, orderId).orElse(null);
            if (order == null) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Order was not found.");
            }
            recheck(actor);
            return order;
        } catch (DataAccessException | TransactionException exception) {
            throw detailUnavailable();
        }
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

    private long authorize() {
        long actor = principals.current().filter(principal -> principal.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        try {
            if (!orderRepository.canReadOwnOrder(actor)) {
                throw denied();
            }
            return actor;
        } catch (DataAccessException exception) {
            throw unavailable();
        }
    }

    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current customer order read permission is required.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Order list is currently unavailable.");
    }

    private ApiException detailUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Order detail is currently unavailable.");
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
