package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.ManagedProductDetail;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.catalog.domain.ProductIdGenerator;
import com.example.smartmall.catalog.domain.ProductWriteRepository;
import com.example.smartmall.catalog.domain.ProductStatusRepository;
import com.example.smartmall.catalog.domain.ProductStatusRepository.ProductOutboxEvent;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import com.example.smartmall.catalog.domain.ProductWriteRepository.ProductRecord;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductWriteService {

    private static final Pattern PRODUCT_NO = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,31}");
    private static final int MAX_SELLING_POINTS = 20;

    private final ProductWriteRepository repository;
    private final ProductAdministrationRepository administrationRepository;
    private final ProductIdGenerator idGenerator;
    private final ObjectMapper objectMapper;
    private final ProductStatusRepository events;
    private final TraceIdGenerator traces;
    private final Clock clock;
    private final CurrentPrincipalProvider principals;

    public ProductWriteService(
            ProductWriteRepository repository,
            ProductAdministrationRepository administrationRepository,
            ProductIdGenerator idGenerator,
            ObjectMapper objectMapper,
            ProductStatusRepository events,TraceIdGenerator traces,Clock clock,
            CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.administrationRepository = administrationRepository;
        this.idGenerator = idGenerator;
        this.objectMapper = objectMapper;
        this.events=events;this.traces=traces;this.clock=clock;
        this.principals = principals;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ManagedProductDetail create(CreateProductCommand command) {
        String productNo = normalizeProductNo(command.productNo());
        String title = normalizeRequired(command.title(), 200, "title");
        String subtitle = normalizeOptional(command.subtitle(), 255, "subtitle");
        String sellingPoints = encodeSellingPoints(command.sellingPoints());
        String detail = normalizePlainText(command.description(), 200_000, "description");
        String policy = normalizePlainText(command.servicePolicy(), 10_000, "servicePolicy");
        try {
            long actor = authorize();
            if (actor != command.actorUserId()) {
                throw denied();
            }
            long categoryId = requireExistingCategory(command.categoryId(), actor);
            Long brandId = optionalExistingBrand(command.brandId(), actor);
            long id = idGenerator.nextId();
            if (repository.existsProductNo(productNo, id)) {
                recheck(actor);
                throw conflict("Product number already exists.");
            }
            try {
                repository.insert(id, productNo, categoryId, brandId, title, subtitle,
                        sellingPoints, detail, policy, command.actorUserId());
            } catch (DuplicateKeyException exception) {
                recheck(actor);
                throw conflict("Product number already exists.");
            }
            var created = requireDetail(id, actor);
            recheck(actor);
            return created;
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ManagedProductDetail update(long id, UpdateProductCommand command) {
        String parsedTitle = command.title() == null
                ? null : normalizeRequired(command.title(), 200, "title");
        String parsedSubtitle = command.subtitleSpecified()
                ? normalizeOptional(command.subtitle(), 255, "subtitle") : null;
        String parsedSellingPoints = command.sellingPointsSpecified()
                ? encodeSellingPoints(command.sellingPoints()) : null;
        String parsedDetail = command.descriptionSpecified()
                ? normalizePlainText(command.description(), 200_000, "description") : null;
        String parsedPolicy = command.servicePolicySpecified()
                ? normalizePlainText(command.servicePolicy(), 10_000, "servicePolicy") : null;
        try {
            long actor = authorize();
            if (actor != command.actorUserId()) {
                throw denied();
            }
            ProductRecord current = repository.findForUpdate(id).orElse(null);
            if (current == null) {
                recheck(actor);
                throw notFound();
            }
            if (current.version() != command.expectedVersion()) {
                throw conflict("Product was changed by another request.");
            }
            long categoryId = current.categoryId();
            if (command.categoryId() != null) {
                categoryId = requireExistingCategory(command.categoryId(), actor);
            }
            Long brandId = current.brandId();
            if (command.brandIdSpecified()) {
                brandId = optionalExistingBrand(command.brandId(), actor);
            }
            String title = parsedTitle == null ? current.title() : parsedTitle;
            String subtitle = command.subtitleSpecified() ? parsedSubtitle : current.subtitle();
            String sellingPoints = command.sellingPointsSpecified()
                    ? parsedSellingPoints : current.sellingPoints();
            String detail = command.descriptionSpecified() ? parsedDetail : current.detailHtml();
            String policy = command.servicePolicySpecified() ? parsedPolicy : current.servicePolicy();
            try {
                if (!repository.update(id, categoryId, brandId, title, subtitle, sellingPoints,
                        detail, policy, command.expectedVersion(), command.actorUserId())) {
                    throw conflict("Product was changed by another request.");
                }
            } catch (DuplicateKeyException exception) {
                throw conflict("Product number already exists.");
            }
            if ("ON_SALE".equals(current.status())) {
                try {
                    long nextVersion=current.version()+1;
                    events.appendOutbox(new ProductOutboxEvent(traces.next(),id,nextVersion,"PRODUCT_UPSERT",
                            objectMapper.writeValueAsString(Map.of("productId",Long.toString(id),"status","ON_SALE","targetVersion",nextVersion)),
                            LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC)));
                } catch (DataAccessException | JsonProcessingException failure) {
                    throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product update could not be queued for indexing.");
                }
            }
            var updated = requireDetail(id, actor);
            recheck(actor);
            return updated;
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    private ManagedProductDetail requireDetail(long id, long actor) {
        var detail = administrationRepository.findDetail(id).orElse(null);
        if (detail == null) {
            recheck(actor);
            throw notFound();
        }
        return detail;
    }

    private long requireExistingCategory(Long value, long actor) {
        if (value == null || value <= 0 || !repository.categoryExists(value)) {
            recheck(actor);
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Category was not found.");
        }
        return value;
    }

    private Long optionalExistingBrand(Long value, long actor) {
        if (value == null) {
            return null;
        }
        if (value <= 0 || !repository.brandExists(value)) {
            recheck(actor);
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Brand was not found.");
        }
        return value;
    }

    private long requireCategory(Long value) {
        if (value == null || value <= 0 || !repository.categoryExists(value)) {
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Category was not found.");
        }
        return value;
    }

    private Long optionalBrand(Long value) {
        if (value == null) {
            return null;
        }
        if (value <= 0 || !repository.brandExists(value)) {
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Brand was not found.");
        }
        return value;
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

    private String normalizeProductNo(String value) {
        String productNo = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!PRODUCT_NO.matcher(productNo).matches()) {
            throw validation("productNo must match [A-Z0-9][A-Z0-9_-]{0,31}.");
        }
        return productNo;
    }

    private String normalizeRequired(String value, int max, String field) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.isEmpty() || normalized.length() > max) {
            throw validation(field + " must contain 1 to " + max + " characters.");
        }
        return normalized;
    }

    private String normalizeOptional(String value, int max, String field) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        if (normalized.length() > max) {
            throw validation(field + " must not exceed " + max + " characters.");
        }
        return normalized.isEmpty() ? null : normalized;
    }

    private String normalizePlainText(String value, int max, String field) {
        String normalized = normalizeOptional(value, max, field);
        if (normalized != null && (normalized.indexOf('<') >= 0 || normalized.indexOf('>') >= 0)) {
            throw validation(field + " currently accepts plain text only.");
        }
        return normalized;
    }

    private String encodeSellingPoints(List<String> values) {
        List<String> normalized = new ArrayList<>();
        Set<String> unique = new HashSet<>();
        for (String value : values == null ? List.<String>of() : values) {
            String point = value == null ? "" : value.trim();
            if (point.isEmpty()) {
                throw validation("sellingPoints cannot contain blank values.");
            }
            if (point.length() > 200 || !unique.add(point)) {
                throw validation("sellingPoints must be unique and contain at most 200 characters each.");
            }
            normalized.add(point);
        }
        if (normalized.size() > MAX_SELLING_POINTS) {
            throw validation("sellingPoints cannot contain more than 20 values.");
        }
        try {
            return objectMapper.writeValueAsString(normalized);
        } catch (JsonProcessingException exception) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "sellingPoints could not be encoded.");
        }
    }

    private ApiException notFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Product was not found.");
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }

    private ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
