package com.example.smartmall.trade.application;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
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
import java.util.function.LongPredicate;
import java.util.function.Supplier;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final TradeIdGenerator idGenerator;
    private final TraceIdGenerator traceIdGenerator;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final CurrentPrincipalProvider principals;

    public PaymentService(
            PaymentRepository paymentRepository,
            TradeIdGenerator idGenerator,
            TraceIdGenerator traceIdGenerator,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager,
            CurrentPrincipalProvider principals) {
        this.paymentRepository = paymentRepository;
        this.idGenerator = idGenerator;
        this.traceIdGenerator = traceIdGenerator;
        this.objectMapper = objectMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.transactionTemplate.setTimeout(10);
        this.principals = principals;
    }

    public PaymentResult pay(
            long userId,
            String idempotencyKey,
            long orderId,
            String result) {
        String normalizedKey = requireIdempotencyKey(idempotencyKey);
        PaymentOutcome outcome = parseOutcome(result);
        byte[] requestHash = requestHash(orderId, outcome);
        long actor = authorizePay();
        if (actor != userId) {
            throw payDenied();
        }

        try {
            Optional<PaymentRecord> existing = paymentRepository.findByIdempotencyKey(normalizedKey);
            if (existing.isPresent()) {
                recheckPay(actor);
                return replayOrConflict(existing.get(), actor, requestHash);
            }

            try {
                PaymentResult created = transactionTemplate.execute(status -> createAttempt(
                        actor, normalizedKey, orderId, outcome, requestHash));
                if (created == null) {
                    throw new IllegalStateException("Payment transaction returned no result.");
                }
                return created;
            } catch (DuplicateKeyException exception) {
                recheckPay(actor);
                PaymentRecord raced = paymentRepository.findByIdempotencyKey(normalizedKey)
                        .orElseThrow(() -> conflict("Order already has a successful payment."));
                return replayOrConflict(raced, actor, requestHash);
            }
        } catch (DataAccessException | TransactionException exception) {
            throw writeUnavailable();
        }
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    public PaymentRecord getLatestOwned(long userId, long orderId) {
        try {
            long actor = authorizeRead();
            if (actor != userId) {
                throw readDenied();
            }
            if (!paymentRepository.ownedOrderExists(actor, orderId)) {
                recheckRead(actor);
                throw notFound("Order was not found.");
            }
            PaymentRecord payment = paymentRepository.findLatestOwnedByOrder(actor, orderId).orElse(null);
            if (payment == null) {
                recheckRead(actor);
                throw notFound("Payment was not found.");
            }
            recheckRead(actor);
            return payment;
        } catch (DataAccessException | TransactionException exception) {
            throw readUnavailable();
        }
    }

    private PaymentResult createAttempt(
            long userId,
            String idempotencyKey,
            long orderId,
            PaymentOutcome outcome,
            byte[] requestHash) {
        try {
            long actor = authorizePay();
            if (actor != userId) {
                throw payDenied();
            }
            PayableOrder order = paymentRepository.lockOwnedOrder(actor, orderId).orElse(null);
            if (order == null) {
                recheckPay(actor);
                throw notFound("Order was not found.");
            }

            Optional<PaymentRecord> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                recheckPay(actor);
                return replayOrConflict(existing.get(), actor, requestHash);
            }

            OrderStatus currentStatus = OrderStatus.valueOf(order.status());
            if (currentStatus != OrderStatus.PENDING_PAYMENT) {
                recheckPay(actor);
                throw conflict("Only PENDING_PAYMENT orders can be paid.");
            }
            if (outcome == PaymentOutcome.SUCCESS
                    && !OrderStateMachine.canTransition(currentStatus, OrderStatus.PAID)) {
                recheckPay(actor);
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
                    recheckPay(actor);
                    throw conflict("Order state changed before payment completed.");
                }
            }
            recheckPay(actor);
            if (outcome == PaymentOutcome.SUCCESS) {
                paymentRepository.insertStatusLog(new PaymentStatusLog(
                        idGenerator.nextId(),
                        order.id(),
                        actor,
                        "Mock payment succeeded",
                        currentTraceId()));
            }

            PaymentRecord created = paymentRepository.findByIdempotencyKey(idempotencyKey)
                    .orElseThrow(() -> new IllegalStateException("Created payment could not be reloaded."));
            return new PaymentResult(created, false);
        } catch (DuplicateKeyException exception) {
            throw exception;
        } catch (DataAccessException | TransactionException exception) {
            throw writeUnavailable();
        }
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

    private long authorizePay() {
        return authorize(paymentRepository::canPayOwnOrder, this::payDenied, this::writeUnavailable);
    }

    private long authorizeRead() {
        return authorize(paymentRepository::canReadOwnOrder, this::readDenied, this::readUnavailable);
    }

    private long authorize(
            LongPredicate granted,
            Supplier<ApiException> denied,
            Supplier<ApiException> unavailable) {
        long actor = principals.current().filter(principal -> principal.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        try {
            if (!granted.test(actor)) {
                throw denied.get();
            }
            return actor;
        } catch (DataAccessException exception) {
            throw unavailable.get();
        }
    }

    private void recheckPay(long actor) {
        if (authorizePay() != actor) {
            throw payDenied();
        }
    }

    private void recheckRead(long actor) {
        if (authorizeRead() != actor) {
            throw readDenied();
        }
    }

    private ApiException payDenied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current customer order pay permission is required.");
    }

    private ApiException readDenied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current customer order read permission is required.");
    }

    private ApiException writeUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Order pay is currently unavailable.");
    }

    private ApiException readUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Order payment is currently unavailable.");
    }

    private ApiException notFound(String message) {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, message);
    }

    private ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
