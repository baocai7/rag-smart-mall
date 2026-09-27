package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.PublicProductDetail;
import com.example.smartmall.catalog.domain.PublicProductPage;
import com.example.smartmall.catalog.domain.PublicProductQuery;
import com.example.smartmall.catalog.domain.PublicProductRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PublicProductService {

    private static final Pattern PRICE = Pattern.compile("[0-9]{1,10}(\\.[0-9]{1,2})?");
    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_PAGE = 10_000;
    private static final int MAX_SIZE = 100;

    private final PublicProductRepository repository;

    public PublicProductService(PublicProductRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public PublicProductPage list(PublicProductListCriteria criteria) {
        if (criteria.q() != null && !criteria.q().isBlank()) {
            throw validation("q is only supported by /api/v1/search/products.");
        }
        requireOnSaleOnly(criteria.onSaleOnly());
        BigDecimal minPrice = parsePrice(criteria.minPrice(), "minPrice");
        BigDecimal maxPrice = parsePrice(criteria.maxPrice(), "maxPrice");
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw validation("minPrice cannot be greater than maxPrice.");
        }
        PublicProductQuery query = new PublicProductQuery(
                parseNullableId(criteria.categoryId(), "categoryId"),
                normalizeBrand(criteria.brand()),
                minPrice,
                maxPrice,
                parseSort(criteria.sort()),
                parseBoundedInteger(criteria.page(), "page", DEFAULT_PAGE, MAX_PAGE),
                parseBoundedInteger(criteria.size(), "size", DEFAULT_SIZE, MAX_SIZE));
        return repository.findPage(query);
    }

    @Transactional(readOnly = true)
    public PublicProductDetail getDetail(long productId) {
        return repository.findDetail(productId)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.RESOURCE_NOT_FOUND, "Product was not found."));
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

    private String normalizeBrand(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String brand = value.trim();
        if (brand.length() > 128) {
            throw validation("brand must contain at most 128 characters.");
        }
        return brand;
    }

    private BigDecimal parsePrice(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim();
        if (!PRICE.matcher(normalized).matches()) {
            throw validation(field + " must be a non-negative decimal with at most 2 fraction digits.");
        }
        return new BigDecimal(normalized);
    }

    private PublicProductQuery.Sort parseSort(String value) {
        String normalized = value == null || value.isBlank()
                ? "relevance" : value.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "relevance" -> PublicProductQuery.Sort.CATALOG;
            case "price_asc" -> PublicProductQuery.Sort.PRICE_ASC;
            case "price_desc" -> PublicProductQuery.Sort.PRICE_DESC;
            default -> throw validation("sort must be relevance, price_asc, or price_desc.");
        };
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

    private void requireOnSaleOnly(String value) {
        if (value == null || value.isBlank() || "true".equalsIgnoreCase(value.trim())
                || "1".equals(value.trim())) {
            return;
        }
        throw validation("onSaleOnly can only be true for the public catalog.");
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
