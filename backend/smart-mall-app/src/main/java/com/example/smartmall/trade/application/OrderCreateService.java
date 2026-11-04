package com.example.smartmall.trade.application;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.example.smartmall.trade.domain.CheckoutAddressRevision;
import com.example.smartmall.trade.domain.CheckoutPreviewSnapshot;
import com.example.smartmall.trade.domain.CheckoutPreviewStore;
import com.example.smartmall.trade.domain.OrderRepository;
import com.example.smartmall.trade.domain.OrderRepository.InventoryReserveLog;
import com.example.smartmall.trade.domain.OrderRepository.InventoryRow;
import com.example.smartmall.trade.domain.OrderRepository.NewOrder;
import com.example.smartmall.trade.domain.OrderRepository.NewOrderAddress;
import com.example.smartmall.trade.domain.OrderRepository.NewOrderItem;
import com.example.smartmall.trade.domain.OrderRepository.NewOrderStatusLog;
import com.example.smartmall.trade.domain.OrderRepository.OrderCreatedEvent;
import com.example.smartmall.trade.domain.OrderRepository.SkuSellableFacts;
import com.example.smartmall.trade.domain.PlacedOrder;
import com.example.smartmall.trade.domain.TradeIdGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class OrderCreateService {

    private static final Logger LOG = LoggerFactory.getLogger(OrderCreateService.class);
    private static final String LOCK_PREFIX = "smart-mall:order-create:v1:";
    private static final Duration LOCK_TTL = Duration.ofSeconds(60);
    private static final String PENDING_PAYMENT = "PENDING_PAYMENT";

    private final CheckoutPreviewService previewService;
    private final CheckoutPreviewStore previewStore;
    private final OrderRepository orderRepository;
    private final TradeIdGenerator idGenerator;
    private final TraceIdGenerator traceIdGenerator;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final CurrentPrincipalProvider principals;

    public OrderCreateService(
            CheckoutPreviewService previewService,
            CheckoutPreviewStore previewStore,
            OrderRepository orderRepository,
            TradeIdGenerator idGenerator,
            TraceIdGenerator traceIdGenerator,
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager,
            CurrentPrincipalProvider principals) {
        this.previewService = previewService;
        this.previewStore = previewStore;
        this.orderRepository = orderRepository;
        this.idGenerator = idGenerator;
        this.traceIdGenerator = traceIdGenerator;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.transactionTemplate.setTimeout(10);
        this.principals = principals;
    }

    public OrderCreateResult create(
            long userId,
            String idempotencyKey,
            String previewToken,
            long addressId,
            String remark) {
        String normalizedKey = requireIdempotencyKey(idempotencyKey);
        String normalizedRemark = normalizeRemark(remark);
        byte[] requestHash = requestHash(addressId, previewToken, normalizedRemark);
        long actor = authorize();
        if (actor != userId) {
            throw denied();
        }

        try {
            Optional<PlacedOrder> existing = orderRepository.findByUserAndIdempotencyKey(
                    actor, normalizedKey);
            if (existing.isPresent()) {
                recheck(actor);
                return replayOrConflict(existing.get(), requestHash);
            }

            String lockKey = LOCK_PREFIX + Long.toUnsignedString(actor) + ":" + normalizedKey;
            boolean locked = tryLock(lockKey);
            try {
                existing = orderRepository.findByUserAndIdempotencyKey(actor, normalizedKey);
                if (existing.isPresent()) {
                    recheck(actor);
                    return replayOrConflict(existing.get(), requestHash);
                }
                CheckoutPreviewSnapshot snapshot = previewService.requireValid(actor, previewToken);
                if (snapshot.addressId() != addressId) {
                    recheck(actor);
                    throw addressNotFound();
                }
                try {
                    PlacedOrder created = transactionTemplate.execute(status -> placeOrder(
                            actor, normalizedKey, previewToken, addressId, normalizedRemark,
                            snapshot, requestHash));
                    return new OrderCreateResult(created, false);
                } catch (DuplicateKeyException exception) {
                    recheck(actor);
                    PlacedOrder raced = orderRepository.findByUserAndIdempotencyKey(actor, normalizedKey)
                            .orElseThrow(() -> exception);
                    return replayOrConflict(raced, requestHash);
                }
            } finally {
                if (locked) {
                    releaseLock(lockKey);
                }
            }
        } catch (DataAccessException | TransactionException exception) {
            throw writeUnavailable();
        }
    }

    private PlacedOrder placeOrder(
            long userId,
            String idempotencyKey,
            String previewToken,
            long addressId,
            String remark,
            CheckoutPreviewSnapshot snapshot,
            byte[] requestHash) {
        try {
            return writeOrder(
                    userId, idempotencyKey, previewToken, addressId, remark, snapshot, requestHash);
        } catch (DuplicateKeyException exception) {
            throw exception;
        } catch (DataAccessException | TransactionException exception) {
            throw writeUnavailable();
        }
    }

    private PlacedOrder writeOrder(
            long userId,
            String idempotencyKey,
            String previewToken,
            long addressId,
            String remark,
            CheckoutPreviewSnapshot snapshot,
            byte[] requestHash) {
        long actor = authorize();
        if (actor != userId) {
            throw denied();
        }
        if (!orderRepository.lockActiveUser(actor)) {
            recheck(actor);
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "User account was not found.");
        }

        CheckoutAddressRevision address = orderRepository.lockOwnedAddress(actor, addressId)
                .orElse(null);
        if (address == null) {
            recheck(actor);
            throw addressNotFound();
        }
        if (!address.updatedAt().equals(snapshot.addressUpdatedAt())) {
            throw conflict("Shipping address changed after checkout preview.");
        }

        List<Long> skuIds = snapshot.items().stream()
                .map(CheckoutPreviewSnapshot.Item::skuId)
                .sorted()
                .distinct()
                .toList();
        Map<Long, SkuSellableFacts> factsBySku = new LinkedHashMap<>();
        for (SkuSellableFacts facts : orderRepository.findSkuSellableFacts(skuIds)) {
            factsBySku.put(facts.skuId(), facts);
        }
        for (CheckoutPreviewSnapshot.Item item : snapshot.items()) {
            SkuSellableFacts facts = factsBySku.get(item.skuId());
            if (facts == null) {
                throw conflict("SKU is no longer available for order creation.");
            }
            if (facts.productId() != item.productId()) {
                throw conflict("SKU product binding changed after checkout preview.");
            }
            if (!facts.productOnSale() || !facts.skuEnabled()) {
                throw conflict("Product or SKU is no longer sellable.");
            }
            if (facts.salePrice().compareTo(item.unitPrice()) != 0) {
                throw conflict("SKU price changed after checkout preview.");
            }
            if (facts.availableQuantity() < item.quantity()) {
                throw conflict("Requested quantity exceeds currently available stock.");
            }
        }

        long orderId = idGenerator.nextId();
        String orderNo = "O" + Long.toUnsignedString(orderId);
        String traceId = currentTraceId();
        orderRepository.insertOrder(new NewOrder(
                orderId,
                orderNo,
                actor,
                snapshot.goodsAmount(),
                snapshot.freightAmount(),
                snapshot.payAmount(),
                idempotencyKey,
                requestHash,
                sha256(previewToken.getBytes(StandardCharsets.US_ASCII)),
                remark));
        recheck(actor);

        List<InventoryRow> lockedRows = orderRepository.lockInventoryRows(skuIds);

        Map<Long, Integer> remainingBySku = new LinkedHashMap<>();
        for (CheckoutPreviewSnapshot.Item item : snapshot.items()) {
            remainingBySku.merge(item.skuId(), item.quantity(), Integer::sum);
        }

        for (InventoryRow row : lockedRows) {
            Integer remaining = remainingBySku.get(row.skuId());
            if (remaining == null || remaining <= 0) {
                continue;
            }
            int allocate = Math.min(remaining, row.availableQty());
            if (allocate <= 0) {
                continue;
            }
            orderRepository.reserveInventory(row.inventoryId(), allocate);
            orderRepository.insertInventoryLog(new InventoryReserveLog(
                    idGenerator.nextId(),
                    row.warehouseId(),
                    row.skuId(),
                    orderId,
                    reserveIdempotencyKey(orderId, row.warehouseId(), row.skuId()),
                    allocate,
                    row.onHandQty(),
                    row.onHandQty(),
                    row.reservedQty(),
                    row.reservedQty() + allocate,
                    "Reserve stock for order " + orderNo,
                    actor,
                    traceId));
            remainingBySku.put(row.skuId(), remaining - allocate);
        }
        for (Map.Entry<Long, Integer> entry : remainingBySku.entrySet()) {
            if (entry.getValue() > 0) {
                throw conflict("Requested quantity exceeds currently available stock.");
            }
        }

        for (CheckoutPreviewSnapshot.Item item : snapshot.items()) {
            SkuSellableFacts facts = factsBySku.get(item.skuId());
            BigDecimal lineAmount = item.unitPrice().multiply(BigDecimal.valueOf(item.quantity()));
            orderRepository.insertOrderItem(new NewOrderItem(
                    idGenerator.nextId(),
                    orderId,
                    item.productId(),
                    item.skuId(),
                    facts.productNo(),
                    facts.skuCode(),
                    facts.title(),
                    facts.specJson() == null ? "{}" : facts.specJson(),
                    facts.imageObjectKey(),
                    item.unitPrice(),
                    item.quantity(),
                    lineAmount));
        }

        byte[] snapshotHash = addressSnapshotHash(address);
        orderRepository.insertOrderAddress(new NewOrderAddress(
                idGenerator.nextId(),
                orderId,
                address.receiverCipher(),
                address.phoneCipher(),
                address.phoneHash(),
                address.provinceCode(),
                address.cityCode(),
                address.districtCode(),
                address.detailCipher(),
                snapshotHash));

        orderRepository.insertStatusLog(new NewOrderStatusLog(
                idGenerator.nextId(),
                orderId,
                PENDING_PAYMENT,
                actor,
                "USER",
                "Order created",
                traceId));
        orderRepository.insertOrderCreatedEvent(new OrderCreatedEvent(
                idGenerator.nextId(),
                traceIdGenerator.next(),
                orderId,
                orderCreatedPayload(orderId, orderNo, snapshot.payAmount())));

        orderRepository.deleteSelectedCartLines(actor, skuIds);
        deletePreviewAfterCommit(previewToken);

        return orderRepository.findByUserAndIdempotencyKey(actor, idempotencyKey)
                .orElseThrow(() -> new IllegalStateException("Created order could not be reloaded"));
    }

    private void deletePreviewAfterCommit(String previewToken) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            previewStore.delete(previewToken);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    previewStore.delete(previewToken);
                } catch (RuntimeException exception) {
                    LOG.warn("checkout_preview_post_commit_delete_failed exceptionType={}",
                            exception.getClass().getSimpleName());
                }
            }
        });
    }

    private OrderCreateResult replayOrConflict(PlacedOrder existing, byte[] requestHash) {
        if (!Arrays.equals(existing.requestHash(), requestHash)) {
            throw conflict("Idempotency-Key was reused with a different request payload.");
        }
        return new OrderCreateResult(existing, true);
    }

    private boolean tryLock(String lockKey) {
        try {
            Boolean acquired = redisTemplate.opsForValue()
                    .setIfAbsent(lockKey, "1", LOCK_TTL);
            return Boolean.TRUE.equals(acquired);
        } catch (RuntimeException exception) {
            LOG.warn("order_create_lock_failed exceptionType={}", exception.getClass().getSimpleName());
            return false;
        }
    }

    private void releaseLock(String lockKey) {
        try {
            redisTemplate.delete(lockKey);
        } catch (RuntimeException exception) {
            LOG.warn("order_create_lock_release_failed exceptionType={}", exception.getClass().getSimpleName());
        }
    }

    private byte[] requestHash(long addressId, String previewToken, String remark) {
        try {
            Map<String, String> canonical = new TreeMap<>();
            canonical.put("addressId", Long.toUnsignedString(addressId));
            canonical.put("previewToken", previewToken);
            if (remark != null) {
                canonical.put("remark", remark);
            }
            return sha256(objectMapper.writeValueAsBytes(canonical));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to hash order create request", exception);
        }
    }

    private byte[] addressSnapshotHash(CheckoutAddressRevision address) {
        try {
            Map<String, String> canonical = new TreeMap<>();
            canonical.put("cityCode", address.cityCode());
            canonical.put("detailCipher", HexFormat.of().formatHex(address.detailCipher()));
            canonical.put("districtCode", address.districtCode());
            canonical.put("phoneCipher", HexFormat.of().formatHex(address.phoneCipher()));
            canonical.put("phoneHash", HexFormat.of().formatHex(address.phoneHash()));
            canonical.put("provinceCode", address.provinceCode());
            canonical.put("receiverCipher", HexFormat.of().formatHex(address.receiverCipher()));
            return sha256(objectMapper.writeValueAsBytes(canonical));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to hash order address snapshot", exception);
        }
    }

    private String orderCreatedPayload(long orderId, String orderNo, BigDecimal payAmount) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "orderId", Long.toUnsignedString(orderId),
                    "orderNo", orderNo,
                    "status", PENDING_PAYMENT,
                    "payAmount", payAmount.toPlainString()));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to serialize order created event", exception);
        }
    }

    private static String reserveIdempotencyKey(long orderId, long warehouseId, long skuId) {
        String value = "OR:"
                + Long.toUnsignedString(orderId) + ":"
                + Long.toUnsignedString(warehouseId) + ":"
                + Long.toUnsignedString(skuId);
        if (value.length() <= 64) {
            return value;
        }
        return "OR:" + HexFormat.of().formatHex(sha256(value.getBytes(StandardCharsets.UTF_8)));
    }

    private static String requireIdempotencyKey(String value) {
        if (value == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Idempotency-Key is required.");
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > 64) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    "Idempotency-Key must be between 1 and 64 characters.");
        }
        return trimmed;
    }

    private static String normalizeRemark(String remark) {
        if (remark == null || remark.isBlank()) {
            return null;
        }
        String trimmed = remark.trim();
        if (trimmed.length() > 100) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED, "remark must be at most 100 characters.");
        }
        return trimmed;
    }

    private String currentTraceId() {
        return TraceContext.currentTraceId()
                .filter(value -> value.length() == 26)
                .orElseGet(traceIdGenerator::next);
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private long authorize() {
        long actor = principals.current().filter(principal -> principal.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        try {
            if (!orderRepository.canCreateOwnOrder(actor)) {
                throw denied();
            }
            return actor;
        } catch (DataAccessException exception) {
            throw writeUnavailable();
        }
    }

    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current customer order permission is required.");
    }

    private ApiException writeUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Order write is currently unavailable.");
    }

    private ApiException addressNotFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Address was not found.");
    }

    private ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
