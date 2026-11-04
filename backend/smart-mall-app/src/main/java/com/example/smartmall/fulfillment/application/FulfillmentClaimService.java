package com.example.smartmall.fulfillment.application;

import com.example.smartmall.fulfillment.domain.FulfillmentClaim;
import com.example.smartmall.fulfillment.domain.FulfillmentClaimRepository;
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.trade.application.OrderActionResult;
import com.example.smartmall.trade.application.OrderLifecycleService;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FulfillmentClaimService {

    private final FulfillmentClaimRepository repository;
    private final FulfillmentIdGenerator idGenerator;
    private final FulfillmentManagementAuthorization authorization;
    private final OrderLifecycleService orderLifecycleService;

    public FulfillmentClaimService(
            FulfillmentClaimRepository repository,
            FulfillmentIdGenerator idGenerator,
            FulfillmentManagementAuthorization authorization,
            OrderLifecycleService orderLifecycleService) {
        this.repository = repository;
        this.idGenerator = idGenerator;
        this.authorization = authorization;
        this.orderLifecycleService = orderLifecycleService;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    public FulfillmentClaimView claim(String orderIdValue, String warehouseIdValue) {
        long orderId = positiveId(orderIdValue, "orderId");
        long warehouseId = positiveId(warehouseIdValue, "warehouseId");
        WarehouseAccessScope scope;
        try {
            scope = authorization.requireCurrentScope();
        } catch (TransactionException exception) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "Fulfillment authorization is temporarily unavailable.");
        }
        if (!repository.canAccessWarehouse(scope, warehouseId)) {
            throw new ApiException(
                    ErrorCode.ACCESS_DENIED,
                    "Warehouse is outside the current account scope.");
        }

        OrderActionResult order;
        try {
            order = orderLifecycleService.startPickingByStaff(scope.userId(), orderId);
        } catch (ApiException exception) {
            if (exception.errorCode() == ErrorCode.RESOURCE_NOT_FOUND) {
                authorization.recheck(scope);
            }
            throw exception;
        }
        if (repository.findExistingClaim(orderId, warehouseId).isPresent()) {
            throw conflict("This order and warehouse group is already claimed.");
        }
        List<FulfillmentClaim.Line> lines = repository.findOutstandingLines(
                orderId, warehouseId);
        if (lines.isEmpty()) {
            throw new ApiException(
                    ErrorCode.BUSINESS_RULE_VIOLATION,
                    "No outstanding reserved inventory exists for this fulfillment group.");
        }

        long shipmentId = idGenerator.nextId();
        Instant claimedAt = Instant.now();
        FulfillmentClaim claim = new FulfillmentClaim(
                shipmentId,
                shipmentNo(shipmentId),
                orderId,
                warehouseId,
                "PICKING",
                claimedAt,
                lines);
        repository.insertClaim(claim);
        WarehouseAccessScope current = authorization.recheck(scope);
        if (!repository.canAccessWarehouse(current, warehouseId)) {
            throw new ApiException(
                    ErrorCode.ACCESS_DENIED,
                    "Warehouse is outside the current account scope.");
        }
        return new FulfillmentClaimView(
                claim.shipmentId(),
                claim.shipmentNo(),
                claim.status(),
                claim.orderId(),
                order.status(),
                order.version(),
                claim.warehouseId(),
                claim.claimedAt(),
                claim.lines().stream().map(line -> new FulfillmentClaimView.Line(
                        line.orderItemId(), line.quantity())).toList());
    }

    private long positiveId(String value, String field) {
        try {
            long id = Long.parseLong(value.trim());
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (RuntimeException exception) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    field + " must be a positive integer.");
        }
    }

    private static String shipmentNo(long shipmentId) {
        return "SHP-" + Long.toUnsignedString(shipmentId, 36).toUpperCase(java.util.Locale.ROOT);
    }

    private static ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
