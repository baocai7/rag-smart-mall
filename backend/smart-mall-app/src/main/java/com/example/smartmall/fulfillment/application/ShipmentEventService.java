package com.example.smartmall.fulfillment.application;

import com.example.smartmall.fulfillment.domain.FulfillmentClaimRepository;
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.ShipmentEvent;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShipmentEventService {

    private final FulfillmentShipmentRepository repository;
    private final FulfillmentClaimRepository accessRepository;
    private final FulfillmentIdGenerator idGenerator;
    private final FulfillmentManagementAuthorization authorization;

    public ShipmentEventService(
            FulfillmentShipmentRepository repository,
            FulfillmentClaimRepository accessRepository,
            FulfillmentIdGenerator idGenerator,
            FulfillmentManagementAuthorization authorization) {
        this.repository = repository;
        this.accessRepository = accessRepository;
        this.idGenerator = idGenerator;
        this.authorization = authorization;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    public ShipmentEventResult append(AppendShipmentEventCommand command) {
        return append(command, "MALL");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public ShipmentEventResult appendFromMockLogistics(AppendShipmentEventCommand command) {
        return append(command, "MOCK_LOGISTICS");
    }

    private ShipmentEventResult append(
            AppendShipmentEventCommand command, String source) {
        long shipmentId = positiveId(command.shipmentId(), "shipmentId");
        String eventType = normalizedEventType(command.eventType());
        Instant eventTime = requireEventTime(command.eventTime());
        String location = normalizeOptional(command.location(), "location", 255);
        String description = requireText(command.description(), "description", 500);
        WarehouseAccessScope scope;
        try {
            scope = "MOCK_LOGISTICS".equals(source)
                    ? authorization.requireMockLogisticsScope()
                    : authorization.requireCurrentScope();
        } catch (TransactionException exception) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "Fulfillment authorization is temporarily unavailable.");
        }

        var reference = repository.findShipment(shipmentId).orElse(null);
        if (reference == null) {
            recheck(scope, source);
            throw missing();
        }
        if (!accessRepository.canAccessWarehouse(scope, reference.warehouseId())) {
            throw new ApiException(
                    ErrorCode.ACCESS_DENIED,
                    "Shipment warehouse is outside the current account scope.");
        }

        var locked = repository.lockShipment(shipmentId).orElse(null);
        if (locked == null) {
            recheck(scope, source);
            throw missing();
        }
        if ("CREATED".equals(locked.status())) {
            throw businessRule("Shipment must be claimed before adding logistics events.");
        }

        var duplicate = repository.findDuplicateShipmentEvent(
                shipmentId, eventType, eventTime, location, description, command.visibleToUser(),
                source);
        if (duplicate.isPresent()) {
            return authorizedResult(scope, locked.warehouseId(), source, duplicate.get(), true);
        }
        repository.findLatestShipmentEvent(shipmentId).ifPresent(latest -> {
            if (eventTime.isBefore(latest.eventTime())) {
                throw businessRule("eventTime must not be earlier than the latest shipment event.");
            }
        });

        ShipmentEvent event = new ShipmentEvent(
                idGenerator.nextId(), shipmentId, eventType, eventTime, location, description,
                command.visibleToUser(), source);
        try {
            repository.insertShipmentEvent(event);
        } catch (DuplicateKeyException exception) {
            var existing = repository.findDuplicateShipmentEvent(
                            shipmentId, eventType, eventTime, location, description,
                            command.visibleToUser(), source)
                    .orElseThrow(() -> exception);
            return authorizedResult(scope, locked.warehouseId(), source, existing, true);
        }
        return authorizedResult(scope, locked.warehouseId(), source, event, false);
    }

    private ShipmentEventResult authorizedResult(WarehouseAccessScope admitted, long warehouseId,
            String source, ShipmentEvent event, boolean replayed) {
        WarehouseAccessScope current = "MOCK_LOGISTICS".equals(source)
                ? authorization.recheckMockLogistics(admitted)
                : authorization.recheck(admitted);
        if (!accessRepository.canAccessWarehouse(current, warehouseId)) {
            throw new ApiException(ErrorCode.ACCESS_DENIED,
                    "Shipment warehouse is outside the current account scope.");
        }
        return new ShipmentEventResult(event, replayed);
    }

    private static String normalizedEventType(String value) {
        if (value == null || value.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "eventType is required.");
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!normalized.matches("PICKED|SHIPPED|TRANSIT|DELIVERED|EXCEPTION")) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "eventType is not supported.");
        }
        return normalized;
    }

    private static Instant requireEventTime(Instant value) {
        if (value == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "eventTime is required.");
        }
        // Use the same precision as event_time DATETIME(3) for lookup, ordering and response.
        return value.truncatedTo(ChronoUnit.MILLIS);
    }

    private static String normalizeOptional(String value, String field, int maximum) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return requireText(value, field, maximum);
    }

    private static String requireText(String value, String field, int maximum) {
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

    private static long positiveId(String value, String field) {
        try {
            long id = Long.parseLong(value.trim());
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (RuntimeException exception) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    field + " must be a positive integer.");
        }
    }

    private void recheck(WarehouseAccessScope scope, String source) {
        if ("MOCK_LOGISTICS".equals(source)) {
            authorization.recheckMockLogistics(scope);
        } else {
            authorization.recheck(scope);
        }
    }

    private static ApiException missing() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Shipment was not found.");
    }

    private static ApiException businessRule(String message) {
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }
}
