package com.example.smartmall.fulfillment.application;

import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
import com.example.smartmall.fulfillment.domain.FulfillmentClaimRepository;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.InventoryDeduction;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.LockedInventory;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.ShipmentEvent;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.ShipmentLine;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.example.smartmall.trade.application.OrderActionResult;
import com.example.smartmall.trade.application.OrderLifecycleService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FulfillmentShipmentService {

    private final FulfillmentShipmentRepository repository;
    private final FulfillmentClaimRepository accessRepository;
    private final FulfillmentIdGenerator idGenerator;
    private final TraceIdGenerator traceIdGenerator;
    private final FulfillmentManagementAuthorization authorization;
    private final OrderLifecycleService orderLifecycleService;

    public FulfillmentShipmentService(
            FulfillmentShipmentRepository repository,
            FulfillmentClaimRepository accessRepository,
            FulfillmentIdGenerator idGenerator,
            TraceIdGenerator traceIdGenerator,
            FulfillmentManagementAuthorization authorization,
            OrderLifecycleService orderLifecycleService) {
        this.repository = repository;
        this.accessRepository = accessRepository;
        this.idGenerator = idGenerator;
        this.traceIdGenerator = traceIdGenerator;
        this.authorization = authorization;
        this.orderLifecycleService = orderLifecycleService;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    public FulfillmentShipmentView ship(ShipFulfillmentCommand command) {
        long shipmentId = positiveId(command.shipmentId(), "shipmentId");
        int expectedVersion = requireVersion(command.version());
        String carrierCode = requireText(
                command.carrierCode(), "carrierCode", 32).toUpperCase(Locale.ROOT);
        String carrierName = requireText(command.carrierName(), "carrierName", 64);
        String trackingNo = requireText(command.trackingNo(), "trackingNo", 64);
        WarehouseAccessScope scope;
        try {
            scope = authorization.requireCurrentScope();
        } catch (TransactionException exception) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "Fulfillment authorization is temporarily unavailable.");
        }

        var reference = repository.findShipment(shipmentId).orElse(null);
        if (reference == null) {
            authorization.recheck(scope);
            throw notFound("Shipment was not found.");
        }
        if (!accessRepository.canAccessWarehouse(scope, reference.warehouseId())) {
            throw new ApiException(
                    ErrorCode.ACCESS_DENIED,
                    "Shipment warehouse is outside the current account scope.");
        }

        OrderActionResult lockedOrder = orderLifecycleService.lockForShippingByStaff(
                reference.orderId());
        var shipment = repository.lockShipment(shipmentId).orElse(null);
        if (shipment == null) {
            authorization.recheck(scope);
            throw notFound("Shipment was not found.");
        }
        if (!"PICKING".equals(shipment.status()) || shipment.version() != expectedVersion) {
            throw conflict("Shipment state or version changed before shipping.");
        }
        List<ShipmentLine> lines = repository.findShipmentLines(shipmentId);
        if (lines.isEmpty()) {
            throw businessRule("Shipment does not contain any items.");
        }

        String traceId = currentTraceId();
        List<FulfillmentShipmentView.InventoryChange> changes = new ArrayList<>();
        try {
            for (ShipmentLine line : lines) {
                LockedInventory inventory = repository.lockInventory(
                                shipment.warehouseId(), line.skuId())
                        .orElseThrow(() -> businessRule(
                                "Inventory balance is missing for a shipment item."));
                if (inventory.onHandQuantity() < line.quantity()
                        || inventory.reservedQuantity() < line.quantity()) {
                    throw businessRule(
                            "On-hand and reserved inventory must cover the shipment quantity.");
                }
                if (!repository.deductInventory(
                        inventory.id(), inventory.version(), line.quantity())) {
                    throw conflict("Inventory version changed before shipping.");
                }
                repository.insertInventoryDeduction(new InventoryDeduction(
                        idGenerator.nextId(),
                        inventory.id(),
                        inventory.warehouseId(),
                        inventory.skuId(),
                        shipment.orderId(),
                        line.quantity(),
                        inventory.onHandQuantity(),
                        inventory.reservedQuantity(),
                        scope.userId(),
                        traceId,
                        inventoryKey(shipment.id(), inventory.id())));
                if (!repository.addShippedQuantity(line.orderItemId(), line.quantity())) {
                    throw businessRule("Order item shipped quantity would exceed ordered quantity.");
                }
                changes.add(new FulfillmentShipmentView.InventoryChange(
                        inventory.skuId(),
                        line.quantity(),
                        inventory.onHandQuantity(),
                        inventory.onHandQuantity() - line.quantity(),
                        inventory.reservedQuantity(),
                        inventory.reservedQuantity() - line.quantity(),
                        inventory.version() + 1));
            }

            Instant shippedAt = Instant.now();
            if (!repository.markShipmentShipped(
                    shipment.id(), expectedVersion, carrierCode, carrierName,
                    trackingNo, shippedAt)) {
                throw conflict("Shipment state or version changed before shipping.");
            }
            repository.insertShipmentEvent(new ShipmentEvent(
                    idGenerator.nextId(),
                    shipment.id(),
                    "SHIPPED",
                    shippedAt,
                    null,
                    "Shipment handed to " + carrierName,
                    true,
                    "MALL"));

            OrderActionResult order = lockedOrder;
            if (!repository.hasOutstandingReservations(shipment.orderId())) {
                order = orderLifecycleService.markShippedByStaff(
                        scope.userId(), shipment.orderId(), lockedOrder.version());
            }
            WarehouseAccessScope currentScope = authorization.recheck(scope);
            if (!accessRepository.canAccessWarehouse(currentScope, shipment.warehouseId())) {
                throw new ApiException(
                        ErrorCode.ACCESS_DENIED,
                        "Shipment warehouse is outside the current account scope.");
            }
            return new FulfillmentShipmentView(
                    shipment.id(),
                    "SHIPPED",
                    expectedVersion + 1,
                    shipment.orderId(),
                    order.status(),
                    order.version(),
                    shipment.warehouseId(),
                    carrierCode,
                    carrierName,
                    trackingNo,
                    shippedAt,
                    changes);
        } catch (DuplicateKeyException exception) {
            throw conflict("Tracking number or shipment deduction was already used.");
        }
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

    private int requireVersion(Integer value) {
        if (value == null || value < 0 || value == Integer.MAX_VALUE) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    "version must be an integer between 0 and 2147483646.");
        }
        return value;
    }

    private String requireText(String value, String field, int maximum) {
        if (value == null || value.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, field + " is required.");
        }
        String normalized = value.trim();
        if (normalized.length() > maximum) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    field + " must contain at most " + maximum + " characters.");
        }
        return normalized;
    }

    private String currentTraceId() {
        return TraceContext.currentTraceId()
                .filter(value -> value.length() == 26)
                .orElseGet(traceIdGenerator::next);
    }

    private static String inventoryKey(long shipmentId, long inventoryId) {
        return "SHIP:" + Long.toUnsignedString(shipmentId, 36) + ":"
                + Long.toUnsignedString(inventoryId, 36);
    }

    private static ApiException notFound(String message) {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, message);
    }

    private static ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }

    private static ApiException businessRule(String message) {
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }
}
