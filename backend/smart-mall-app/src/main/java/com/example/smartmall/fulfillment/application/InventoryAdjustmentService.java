package com.example.smartmall.fulfillment.application;

import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
import com.example.smartmall.fulfillment.domain.InventoryAdjustment;
import com.example.smartmall.fulfillment.domain.InventoryAdjustmentRepository;
import com.example.smartmall.fulfillment.domain.LockedInventoryBalance;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class InventoryAdjustmentService {

    private final InventoryAdjustmentRepository repository;
    private final FulfillmentIdGenerator idGenerator;
    private final TraceIdGenerator traceIdGenerator;
    private final InventoryManagementAuthorization authorization;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    public InventoryAdjustmentService(
            InventoryAdjustmentRepository repository,
            FulfillmentIdGenerator idGenerator,
            TraceIdGenerator traceIdGenerator,
            InventoryManagementAuthorization authorization,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.idGenerator = idGenerator;
        this.traceIdGenerator = traceIdGenerator;
        this.authorization = authorization;
        this.objectMapper = objectMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.transactionTemplate.setTimeout(5);
    }

    public InventoryAdjustmentResult adjust(AdjustInventoryCommand command) {
        long inventoryId = positiveId(command.inventoryId());
        int delta = requireDelta(command.deltaOnHand());
        int version = requireVersion(command.version());
        String reason = requireReason(command.reason());
        String key = requireIdempotencyKey(command.idempotencyKey());
        byte[] requestHash = requestHash(inventoryId, delta, version, reason);

        try {
            try {
                return requireResult(transactionTemplate.execute(status -> {
                    WarehouseAccessScope scope = authorization.requireCurrentScope();
                    InventoryAdjustmentResult result = create(scope, scope.userId(), inventoryId,
                            delta, version, reason, key, requestHash);
                    recheckInventory(scope, inventoryId);
                    return result;
                }));
            } catch (DuplicateKeyException exception) {
                // The failed transaction has rolled back. A raced replay gets fresh admission
                // and warehouse checks in its own transaction, including before returning data.
                return requireResult(transactionTemplate.execute(status -> {
                    WarehouseAccessScope scope = authorization.requireCurrentScope();
                    recheckInventory(scope, inventoryId);
                    InventoryAdjustment raced = repository.findByIdempotencyKey(key)
                            .orElseThrow(() -> conflict(
                                    "Inventory adjustment conflicted with another request."));
                    InventoryAdjustmentResult result = replayOrConflict(
                            raced, scope.userId(), requestHash);
                    recheckInventory(scope, inventoryId);
                    return result;
                }));
            }
        } catch (DataAccessException | TransactionException exception) {
            throw InventoryManagementAuthorization.unavailable();
        }
    }

    private InventoryAdjustmentResult requireResult(InventoryAdjustmentResult result) {
        if (result == null) {
            throw new IllegalStateException("Inventory adjustment returned no result.");
        }
        return result;
    }

    private void recheckInventory(WarehouseAccessScope scope, long inventoryId) {
        WarehouseAccessScope current = authorization.recheck(scope);
        repository.lockAccessibleInventory(current, inventoryId)
                .orElseThrow(() -> notFound("Inventory balance was not found."));
    }

    private InventoryAdjustmentResult create(
            WarehouseAccessScope scope,
            long actorUserId,
            long inventoryId,
            int delta,
            int expectedVersion,
            String reason,
            String key,
            byte[] requestHash) {
        LockedInventoryBalance balance = repository.lockAccessibleInventory(scope, inventoryId).orElse(null);
        if (balance == null) {
            authorization.recheck(scope);
            throw notFound("Inventory balance was not found.");
        }
        var existing = repository.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            return replayOrConflict(existing.get(), actorUserId, requestHash);
        }
        if (balance.version() != expectedVersion) {
            throw conflict("Inventory version changed before adjustment.");
        }
        long afterOnHand = (long) balance.onHandQuantity() + delta;
        if (afterOnHand < balance.reservedQuantity() || afterOnHand > Integer.MAX_VALUE) {
            throw new ApiException(
                    ErrorCode.BUSINESS_RULE_VIOLATION,
                    "Adjusted on-hand quantity must cover reserved quantity.");
        }
        if (!repository.updateOnHand(inventoryId, expectedVersion, delta)) {
            throw conflict("Inventory version changed before adjustment.");
        }

        InventoryAdjustment adjustment = new InventoryAdjustment(
                idGenerator.nextId(),
                inventoryId,
                balance.warehouseId(),
                balance.skuId(),
                key,
                requestHash,
                delta,
                balance.onHandQuantity(),
                (int) afterOnHand,
                balance.reservedQuantity(),
                expectedVersion,
                expectedVersion + 1,
                reason,
                actorUserId,
                currentTraceId(),
                LocalDateTime.now(ZoneOffset.UTC));
        repository.insertAdjustment(adjustment);
        return new InventoryAdjustmentResult(adjustment, false);
    }

    private InventoryAdjustmentResult replayOrConflict(
            InventoryAdjustment existing, long actorUserId, byte[] requestHash) {
        if (existing.actorUserId() != actorUserId
                || !Arrays.equals(existing.requestHash(), requestHash)) {
            throw conflict("Idempotency-Key was reused with a different adjustment request.");
        }
        return new InventoryAdjustmentResult(existing, true);
    }

    private byte[] requestHash(long inventoryId, int delta, int version, String reason) {
        try {
            Map<String, Object> canonical = new TreeMap<>();
            canonical.put("deltaOnHand", delta);
            canonical.put("inventoryId", inventoryId);
            canonical.put("reason", reason);
            canonical.put("version", version);
            return sha256(objectMapper.writeValueAsBytes(canonical));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to hash inventory adjustment.", exception);
        }
    }

    private long positiveId(String value) {
        try {
            long id = Long.parseLong(value.trim());
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (RuntimeException exception) {
            throw validation("inventoryId must be a positive integer.");
        }
    }

    private int requireDelta(Integer value) {
        if (value == null || value == 0) {
            throw validation("deltaOnHand must be a non-zero integer.");
        }
        return value;
    }

    private int requireVersion(Integer value) {
        if (value == null || value < 0 || value == Integer.MAX_VALUE) {
            throw validation("version must be an integer between 0 and 2147483646.");
        }
        return value;
    }

    private String requireReason(String value) {
        if (value == null || value.isBlank()) {
            throw validation("reason is required.");
        }
        String reason = value.trim();
        if (reason.length() > 500) {
            throw validation("reason must contain at most 500 characters.");
        }
        return reason;
    }

    private String requireIdempotencyKey(String value) {
        if (value == null || value.isBlank()) {
            throw validation("Idempotency-Key is required.");
        }
        String key = value.trim();
        if (key.length() > 64) {
            throw validation("Idempotency-Key must be between 1 and 64 characters.");
        }
        return key;
    }

    private String currentTraceId() {
        return TraceContext.currentTraceId()
                .filter(value -> value.length() == 26)
                .orElseGet(traceIdGenerator::next);
    }

    private byte[] sha256(byte[] value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }

    private ApiException notFound(String message) {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, message);
    }

    private ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
