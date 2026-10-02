package com.example.smartmall.fulfillment.application;

import com.example.smartmall.auth.application.UserAddressService;
import com.example.smartmall.fulfillment.domain.FulfillmentOrderGroup;
import com.example.smartmall.fulfillment.domain.FulfillmentQueuePage;
import com.example.smartmall.fulfillment.domain.FulfillmentQueueQuery;
import com.example.smartmall.fulfillment.domain.FulfillmentQueueRepository;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FulfillmentQueueService {

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_PAGE = 10_000;
    private static final int MAX_SIZE = 100;

    private final FulfillmentQueueRepository repository;
    private final UserAddressService userAddressService;
    private final CurrentPrincipalProvider principalProvider;

    public FulfillmentQueueService(
            FulfillmentQueueRepository repository,
            UserAddressService userAddressService,
            CurrentPrincipalProvider principalProvider) {
        this.repository = repository;
        this.userAddressService = userAddressService;
        this.principalProvider = principalProvider;
    }

    @Transactional(readOnly = true)
    public FulfillmentQueueView list(FulfillmentQueueCriteria criteria) {
        Instant paidFrom = parseInstant(criteria.paidFrom(), "paidFrom");
        Instant paidTo = parseInstant(criteria.paidTo(), "paidTo");
        if (paidFrom != null && paidTo != null && paidFrom.isAfter(paidTo)) {
            throw validation("paidFrom must be before or equal to paidTo.");
        }
        FulfillmentQueuePage page = repository.findQueue(
                currentScope(),
                new FulfillmentQueueQuery(
                        parseNullableId(criteria.warehouseId(), "warehouseId"),
                        parseStatus(criteria.status()),
                        paidFrom,
                        paidTo,
                        parseBoundedInteger(criteria.page(), "page", DEFAULT_PAGE, MAX_PAGE),
                        parseBoundedInteger(criteria.size(), "size", DEFAULT_SIZE, MAX_SIZE)));
        return new FulfillmentQueueView(
                page.items().stream().map(this::toView).toList(),
                page.total(),
                page.page(),
                page.size());
    }

    private FulfillmentQueueView.Item toView(FulfillmentOrderGroup group) {
        var address = userAddressService.revealMaskedAddressSnapshot(
                group.receiverCipher(),
                group.phoneCipher(),
                group.detailCipher(),
                group.provinceCode(),
                group.cityCode(),
                group.districtCode());
        return new FulfillmentQueueView.Item(
                group.orderId(),
                group.orderNo(),
                group.status(),
                group.paidAt(),
                group.createdAt(),
                group.version(),
                new FulfillmentQueueView.Warehouse(
                        group.warehouseId(), group.warehouseCode(), group.warehouseName()),
                new FulfillmentQueueView.Recipient(
                        address.receiver(), address.phone(), address.province(), address.city(),
                        address.district(), address.detail()),
                group.lines().stream().map(line -> new FulfillmentQueueView.Line(
                        line.orderItemId(),
                        line.skuId(),
                        line.skuCode(),
                        line.title(),
                        line.specJson(),
                        line.orderedQuantity(),
                        line.remainingQuantity())).toList());
    }

    private WarehouseAccessScope currentScope() {
        CurrentPrincipal principal = principalProvider.current()
                .orElseThrow(() -> new IllegalStateException(
                        "Authenticated principal is unavailable"));
        return new WarehouseAccessScope(
                principal.userId(), principal.roles().contains("PLATFORM_ADMIN"));
    }

    private String parseStatus(String value) {
        if (value == null || value.isBlank() || "ALL".equalsIgnoreCase(value.trim())) {
            return null;
        }
        String status = value.trim().toUpperCase(java.util.Locale.ROOT);
        if (!"PAID".equals(status) && !"PICKING".equals(status)) {
            throw validation("status must be ALL, PAID or PICKING.");
        }
        return status;
    }

    private Instant parseInstant(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value.trim());
        } catch (DateTimeParseException exception) {
            throw validation(field + " must be an ISO-8601 UTC instant.");
        }
    }

    private Long parseNullableId(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            long id = Long.parseLong(value.trim());
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (RuntimeException exception) {
            throw validation(field + " must be a positive integer.");
        }
    }

    private int parseBoundedInteger(String value, String field, int defaultValue, int maximum) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            int number = Integer.parseInt(value.trim());
            if (number < 1 || number > maximum) {
                throw new NumberFormatException();
            }
            return number;
        } catch (NumberFormatException exception) {
            throw validation(field + " must be an integer between 1 and " + maximum + ".");
        }
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
