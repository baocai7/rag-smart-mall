package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.ManagedProductPage;
import com.example.smartmall.catalog.domain.ManagedProductDetail;
import com.example.smartmall.catalog.domain.ManagedProductQuery;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductAdministrationService {

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_PAGE = 10_000;
    private static final int MAX_SIZE = 100;

    private final ProductAdministrationRepository repository;

    public ProductAdministrationService(ProductAdministrationRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public ManagedProductPage list(AdminProductListCriteria criteria) {
        ManagedProductQuery query = new ManagedProductQuery(
                normalizeKeyword(criteria.q()),
                parseNullableId(criteria.categoryId(), "categoryId"),
                parseStatus(criteria.status()),
                parseBoundedInteger(criteria.page(), "page", DEFAULT_PAGE, MAX_PAGE),
                parseBoundedInteger(criteria.size(), "size", DEFAULT_SIZE, MAX_SIZE));
        return repository.findPage(query);
    }

    @Transactional(readOnly = true)
    public ManagedProductDetail getDetail(long productId) {
        return repository.findDetail(productId)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.RESOURCE_NOT_FOUND, "Product was not found."));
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

    private Long parseNullableId(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            long id = Long.parseUnsignedLong(value.trim());
            if (id < 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException exception) {
            throw validation(field + " must be an unsigned integer within the supported ID range.");
        }
    }

    private ManagedProductQuery.Status parseStatus(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return ManagedProductQuery.Status.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw validation("status must be DRAFT, PENDING_REVIEW, ON_SALE, or OFF_SALE.");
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
