package com.example.smartmall.trade.application;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.example.smartmall.trade.domain.OrderStateMachine;
import com.example.smartmall.trade.domain.OrderStatus;
import com.example.smartmall.trade.domain.PaymentOutcome;
import com.example.smartmall.trade.domain.PaymentRecord;
import com.example.smartmall.trade.domain.PaymentRepository;
import com.example.smartmall.trade.domain.PaymentRepository.NewPayment;
import com.example.smartmall.trade.domain.PaymentRepository.PayableOrder;
import com.example.smartmall.trade.domain.PaymentRepository.PaymentStatusLog;
import com.example.smartmall.trade.domain.TradeIdGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final TradeIdGenerator idGenerator;
    private final TraceIdGenerator traceIdGenerator;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    public PaymentService(
            PaymentRepository paymentRepository,
            TradeIdGenerator idGenerator,
            TraceIdGenerator traceIdGenerator,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager) {
        this.paymentRepository = paymentRepository;
        this.idGenerator = idGenerator;
        this.traceIdGenerator = traceIdGenerator;
        this.objectMapper = objectMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public PaymentResult pay(
            long userId,
            String idempotencyKey,
            long orderId,
            String result) {
        String normalizedKey = requireIdempotencyKey(idempotencyKey);
        PaymentOutcome outcome = parseOutcome(result);
        byte[] requestHash = requestHash(orderId, outcome);

        Optional<PaymentRecord> existing = paymentRepository.findByIdempotencyKey(normalizedKey);
        if (existing.isPresent()) {
            return replayOrConflict(existing.get(), userId, requestHash);
        }

        try {
            PaymentResult created = transactionTemplate.execute(status -> createAttempt(
                    userId, normalizedKey, orderId, outcome, requestHash));
            if (created == null) {
                throw new IllegalStateException("Payment transaction returned no result.");
            }
            return created;
        } catch (DuplicateKeyException exception) {
            PaymentRecord raced = paymentRepository.findByIdempotencyKey(normalizedKey)
                    .orElseThrow(() -> conflict("Order already has a successful payment."));
            return replayOrConflict(raced, userId, requestHash);
        }
    }

    @Transactional(readOnly = true)
    public PaymentRecord getLatestOwned(long userId, long orderId) {
        if (!paymentRepository.ownedOrderExists(userId, orderId)) {
            throw notFound("Order was not found.");
        }
        return paymentRepository.findLatestOwnedByOrder(userId, orderId)
                .orElseThrow(() -> notFound("Payment was not found."));
    }

    private PaymentResult createAttempt(
            long userId,
            String idempotencyKey,
            long orderId,
            PaymentOutcome outcome,
            byte[] requestHash) {
        PayableOrder order = paymentRepository.lockOwnedOrder(userId, orderId)
                .orElseThrow(() -> notFound("Order was not found."));

        Optional<PaymentRecord> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return replayOrConflict(existing.get(), userId, requestHash);
        }

        OrderStatus currentStatus = OrderStatus.valueOf(order.status());
        if (currentStatus != OrderStatus.PENDING_PAYMENT) {
            throw conflict("Only PENDING_PAYMENT orders can be paid.");
        }
        if (outcome == PaymentOutcome.SUCCESS
                && !OrderStateMachine.canTransition(currentStatus, OrderStatus.PAID)) {
            throw conflict("Order cannot transition to PAID.");
        }

        long paymentId = idGenerator.nextId();
        String paymentNo = "P" + Long.toUnsignedString(paymentId);
        Instant paidAt = outcome == PaymentOutcome.SUCCESS ? Instant.now() : null;
        String externalTxnNo = outcome == PaymentOutcome.SUCCESS ? "MOCK-" + paymentNo : null;
        paymentRepository.insertPayment(new NewPayment(
                paymentId,
                paymentNo,
                order.id(),
                outcome.name(),
                order.payableAmount(),
                idempotencyKey,
                externalTxnNo,
                requestHash,
                responseCode(outcome),
                paidAt));

        if (outcome == PaymentOutcome.SUCCESS) {
            if (!paymentRepository.markOrderPaid(order.id(), order.version(), paidAt)) {
                throw conflict("Order state changed before payment completed.");
            }
            paymentRepository.insertStatusLog(new PaymentStatusLog(
                    idGenerator.nextId(),
                    order.id(),
                    userId,
                    "Mock payment succeeded",
                    currentTraceId()));
        }

        PaymentRecord created = paymentRepository.findByIdempotencyKey(idempotencyKey)
                .orElseThrow(() -> new IllegalStateException("Created payment could not be reloaded."));
        return new PaymentResult(created, false);
    }

    private PaymentResult replayOrConflict(
            PaymentRecord existing,
            long userId,
            byte[] requestHash) {
        if (existing.userId() != userId || !Arrays.equals(existing.requestHash(), requestHash)) {
            throw conflict("Idempotency-Key was reused with a different payment request.");
        }
        return new PaymentResult(existing, true);
    }

    private PaymentOutcome parseOutcome(String value) {
        try {
            return PaymentOutcome.fromCode(value);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    "result must be SUCCESS, FAILED, or CANCELLED.");
        }
    }

    private byte[] requestHash(long orderId, PaymentOutcome outcome) {
        try {
            Map<String, String> canonical = new TreeMap<>();
            canonical.put("orderId", Long.toUnsignedString(orderId));
            canonical.put("result", outcome.name());
            return sha256(objectMapper.writeValueAsBytes(canonical));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to hash mock-payment request.", exception);
        }
    }

    private String currentTraceId() {
        return TraceContext.currentTraceId()
                .filter(value -> value.length() == 26)
                .orElseGet(traceIdGenerator::next);
    }

    private static String responseCode(PaymentOutcome outcome) {
        return switch (outcome) {
            case SUCCESS -> "MOCK_SUCCESS";
            case FAILED -> "MOCK_FAILED";
            case CANCELLED -> "MOCK_CANCELLED";
        };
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

    private static byte[] sha256(byte[] value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    private ApiException notFound(String message) {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, message);
    }

    private ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
