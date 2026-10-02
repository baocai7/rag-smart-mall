package com.example.smartmall.fulfillment.application;

import com.example.smartmall.fulfillment.domain.FulfillmentReadRepository;
import com.example.smartmall.fulfillment.domain.InventoryBalancePage;
import com.example.smartmall.fulfillment.domain.InventoryLedgerPage;
import com.example.smartmall.fulfillment.domain.InventorySearchQuery;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.fulfillment.domain.WarehouseSummary;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FulfillmentReadService {

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_PAGE = 10_000;
    private static final int MAX_SIZE = 100;

    private final FulfillmentReadRepository repository;
    private final CurrentPrincipalProvider currentPrincipalProvider;

    public FulfillmentReadService(
            FulfillmentReadRepository repository,
            CurrentPrincipalProvider currentPrincipalProvider) {
        this.repository = repository;
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    @Transactional(readOnly = true)
    public List<WarehouseSummary> listWarehouses() {
        return repository.findWarehouses(currentScope());
    }

    @Transactional(readOnly = true)
    public InventoryBalancePage listInventory(InventoryListCriteria criteria) {
        InventorySearchQuery query = new InventorySearchQuery(
                parseNullableId(criteria.warehouseId(), "warehouseId"),
                parseNullableId(criteria.skuId(), "skuId"),
                normalizeKeyword(criteria.q()),
                parseBoundedInteger(criteria.page(), "page", DEFAULT_PAGE, MAX_PAGE),
                parseBoundedInteger(criteria.size(), "size", DEFAULT_SIZE, MAX_SIZE));
        return repository.findInventory(currentScope(), query);
    }

    @Transactional(readOnly = true)
    public InventoryLedgerPage listInventoryLedger(
            String inventoryId, InventoryLedgerCriteria criteria) {
        long parsedInventoryId = parseRequiredId(inventoryId, "inventoryId");
        WarehouseAccessScope scope = currentScope();
        if (!repository.canReadInventory(scope, parsedInventoryId)) {
            throw new ApiException(
                    ErrorCode.RESOURCE_NOT_FOUND, "Inventory balance was not found.");
        }
        return repository.findInventoryLedger(
                scope,
                parsedInventoryId,
                parseBoundedInteger(criteria.page(), "page", DEFAULT_PAGE, MAX_PAGE),
                parseBoundedInteger(criteria.size(), "size", DEFAULT_SIZE, MAX_SIZE));
    }

    private WarehouseAccessScope currentScope() {
        CurrentPrincipal principal = currentPrincipalProvider.current()
                .orElseThrow(() -> new IllegalStateException(
                        "Authenticated principal is unavailable"));
        return new WarehouseAccessScope(
                principal.userId(), principal.roles().contains("PLATFORM_ADMIN"));
    }

    private Long parseNullableId(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return parseRequiredId(value, field);
    }

    private long parseRequiredId(String value, String field) {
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

    private String normalizeKeyword(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String keyword = value.trim();
        if (keyword.length() > 200) {
            throw validation("q must contain at most 200 characters.");
        }
        return keyword;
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
