package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.ManagedProductDetail;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.catalog.domain.ProductStatusRepository;
import com.example.smartmall.catalog.domain.ProductStatusRepository.LockedProduct;
import com.example.smartmall.catalog.domain.ProductStatusRepository.ProductOutboxEvent;
import com.example.smartmall.catalog.domain.ProductStatusRepository.ProductStatusAudit;
import com.example.smartmall.catalog.domain.ProductStatusRepository.PublicationReadiness;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductStatusService {

    private static final String DRAFT = "DRAFT";
    private static final String PENDING_REVIEW = "PENDING_REVIEW";
    private static final String ON_SALE = "ON_SALE";
    private static final String OFF_SALE = "OFF_SALE";

    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = Map.of(
            DRAFT, Set.of(PENDING_REVIEW),
            PENDING_REVIEW, Set.of(ON_SALE),
            ON_SALE, Set.of(OFF_SALE),
            OFF_SALE, Set.of(PENDING_REVIEW));

    private final ProductStatusRepository repository;
    private final ProductAdministrationRepository administrationRepository;
    private final TraceIdGenerator idGenerator;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final CurrentPrincipalProvider principals;

    public ProductStatusService(
            ProductStatusRepository repository,
            ProductAdministrationRepository administrationRepository,
            TraceIdGenerator idGenerator,
            ObjectMapper objectMapper,
            Clock clock,
            CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.administrationRepository = administrationRepository;
        this.idGenerator = idGenerator;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.principals = principals;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ProductStatusChangeResult change(long productId, ChangeProductStatusCommand command) {
        String targetStatus = normalizeStatus(command.targetStatus());
        try {
            long actor = authorize();
            if (actor != command.actorUserId()) {
                throw denied();
            }
            LockedProduct current = repository.findForUpdate(productId).orElse(null);
            if (current == null) {
                recheck(actor);
                throw notFound();
            }
            if (current.version() != command.expectedVersion()) {
                throw conflict("Product was changed by another request.");
            }
            if (!ALLOWED_TRANSITIONS.getOrDefault(current.status(), Set.of()).contains(targetStatus)) {
                throw ruleViolation(
                        "Product status cannot change from " + current.status() + " to " + targetStatus + ".");
            }
            if (ON_SALE.equals(targetStatus)) {
                PublicationReadiness readiness = repository.publicationReadiness(
                        current.id(), current.categoryId());
                if (!readiness.ready()) {
                    recheck(actor);
                    requirePublicationReadiness(readiness);
                }
            }

            LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
            long nextVersion = current.version() + 1;
            if (!repository.updateStatus(
                    current.id(), targetStatus, current.version(), command.actorUserId(), now)) {
                throw conflict("Product was changed by another request.");
            }

            String eventId = idGenerator.next();
            repository.appendOutbox(new ProductOutboxEvent(
                    eventId,
                    current.id(),
                    nextVersion,
                    ON_SALE.equals(targetStatus) ? "PRODUCT_UPSERT" : "PRODUCT_DELETE",
                    outboxPayload(current.id(), targetStatus, nextVersion),
                    now));
            repository.appendAudit(new ProductStatusAudit(
                    TraceContext.currentTraceId().orElseGet(idGenerator::next),
                    command.actorUserId(),
                    auditRole(command.actorRoles()),
                    current.id(),
                    current.status(),
                    targetStatus,
                    current.version(),
                    nextVersion,
                    now));

            ManagedProductDetail detail = administrationRepository.findDetail(current.id()).orElse(null);
            if (detail == null) {
                recheck(actor);
                throw notFound();
            }
            recheck(actor);
            return new ProductStatusChangeResult(detail, eventId);
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    private String normalizeStatus(String value) {
        String status = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!Set.of(DRAFT, PENDING_REVIEW, ON_SALE, OFF_SALE).contains(status)) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    "status must be DRAFT, PENDING_REVIEW, ON_SALE, or OFF_SALE.");
        }
        return status;
    }

    private void requirePublicationReadiness(PublicationReadiness readiness) {
        StringBuilder message = new StringBuilder("Product cannot be published:");
        if (!readiness.categoryEnabled()) {
            message.append(" category must be enabled;");
        }
        if (!readiness.mainImageActive()) {
            message.append(" an active main image is required;");
        }
        if (!readiness.sellableSkuPresent()) {
            message.append(" at least one enabled SKU is required;");
        }
        throw ruleViolation(message.toString());
    }

    private String outboxPayload(long productId, String status, long targetVersion) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "productId", Long.toUnsignedString(productId),
                    "status", status,
                    "targetVersion", targetVersion));
        } catch (JsonProcessingException exception) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "Product event could not be encoded.");
        }
    }

    private String auditRole(Set<String> roles) {
        if (roles.contains("PLATFORM_ADMIN")) {
            return "PLATFORM_ADMIN";
        }
        if (roles.contains("PRODUCT_OPERATOR")) {
            return "PRODUCT_OPERATOR";
        }
        return roles.stream().sorted(Comparator.naturalOrder()).findFirst().orElse(null);
    }

    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }

    private long authorize() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        if (!administrationRepository.mayManage(actor)) {
            throw denied();
        }
        return actor;
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current catalog permission is required.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Product administration is currently unavailable.");
    }

    private ApiException notFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Product was not found.");
    }

    private ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }

    private ApiException ruleViolation(String message) {
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }
}
