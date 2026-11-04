package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.ManagedProductDetail;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.catalog.domain.ProductSkuIdGenerator;
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository;
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository.SkuAttributeDefinition;
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository.SkuRecord;
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository.SkuSpecValue;
import com.example.smartmall.catalog.domain.ProductWriteRepository;
import com.example.smartmall.catalog.domain.ProductWriteRepository.ProductRecord;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductSkuWriteService {

    private static final Pattern SKU_CODE = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,63}");
    private static final Pattern PRICE = Pattern.compile("[0-9]{1,10}(\\.[0-9]{1,2})?");
    private static final BigDecimal MAX_PRICE = new BigDecimal("9999999999.99");
    private static final Set<String> EDITABLE_PRODUCT_STATUSES = Set.of("DRAFT", "OFF_SALE");

    private final ProductWriteRepository productRepository;
    private final ProductSkuWriteRepository skuRepository;
    private final ProductAdministrationRepository administrationRepository;
    private final ProductSkuIdGenerator idGenerator;
    private final ObjectMapper objectMapper;
    private final CurrentPrincipalProvider principals;

    public ProductSkuWriteService(
            ProductWriteRepository productRepository,
            ProductSkuWriteRepository skuRepository,
            ProductAdministrationRepository administrationRepository,
            ProductSkuIdGenerator idGenerator,
            ObjectMapper objectMapper,
            CurrentPrincipalProvider principals) {
        this.productRepository = productRepository;
        this.skuRepository = skuRepository;
        this.administrationRepository = administrationRepository;
        this.idGenerator = idGenerator;
        this.objectMapper = objectMapper;
        this.principals = principals;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public SkuMutationResult create(long productId, CreateProductSkuCommand command) {
        String skuCode = normalizeSkuCode(command.skuCode());
        String barcode = normalizeBarcode(command.barcode());
        BigDecimal salePrice = normalizePrice(command.salePrice(), false, "salePrice");
        BigDecimal marketPrice = normalizePrice(command.marketPrice(), true, "marketPrice");
        if (command.weightGrams() == null || command.weightGrams() < 0) {
            throw validation("weightGrams must be greater than or equal to 0.");
        }
        int sortOrder = command.sortOrder() == null ? 0 : command.sortOrder();
        if (sortOrder < 0) {
            throw validation("sort must be greater than or equal to 0.");
        }
        boolean enabled = command.enabled() == null || command.enabled();
        try {
            long actor = authorize();
            if (actor != command.actorUserId()) {
                throw denied();
            }
            ProductRecord product = productRepository.findForUpdate(productId).orElse(null);
            if (product == null) {
                recheck(actor);
                throw productNotFound();
            }
            if (product.version() != command.expectedProductVersion()) {
                throw conflict("Product was changed by another request.");
            }
            if (!EDITABLE_PRODUCT_STATUSES.contains(product.status())) {
                recheck(actor);
                throw business("SKU changes require a DRAFT or OFF_SALE product.");
            }
            long skuId = idGenerator.nextId();
            NormalizedSpecs specs = normalizeSpecs(product.categoryId(), command.specs());
            NormalizedSku normalized = new NormalizedSku(
                    skuCode, barcode, specs.json(), sha256(specs.json()), salePrice, marketPrice,
                    command.weightGrams(), enabled ? "ENABLED" : "DISABLED", sortOrder, specs.values());
            requireUnique(productId, skuId, normalized, actor);
            try {
                skuRepository.insert(
                        skuId, productId, normalized.skuCode(), normalized.barcode(),
                        normalized.specJson(), normalized.specHash(), normalized.salePrice(),
                        normalized.marketPrice(), normalized.weightGrams(), normalized.status(),
                        normalized.sortOrder());
                skuRepository.insertSpecs(skuId, normalized.specs());
                bumpProduct(productId, command.expectedProductVersion(), command.actorUserId());
            } catch (DuplicateKeyException exception) {
                recheck(actor);
                throw conflict("SKU code, barcode, or specification combination already exists.");
            }
            var created = requireDetail(productId, actor);
            recheck(actor);
            return new SkuMutationResult(skuId, created);
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ManagedProductDetail replace(
            long productId, long skuId, ReplaceProductSkuCommand command) {
        String skuCode = normalizeSkuCode(command.skuCode());
        String barcode = normalizeBarcode(command.barcode());
        BigDecimal salePrice = normalizePrice(command.salePrice(), false, "salePrice");
        BigDecimal marketPrice = normalizePrice(command.marketPrice(), true, "marketPrice");
        if (command.weightGrams() < 0) {
            throw validation("weightGrams must be greater than or equal to 0.");
        }
        if (command.sortOrder() < 0) {
            throw validation("sort must be greater than or equal to 0.");
        }
        try {
            long actor = authorize();
            if (actor != command.actorUserId()) {
                throw denied();
            }
            ProductRecord product = productRepository.findForUpdate(productId).orElse(null);
            if (product == null) {
                recheck(actor);
                throw productNotFound();
            }
            if (product.version() != command.expectedProductVersion()) {
                throw conflict("Product was changed by another request.");
            }
            if (!EDITABLE_PRODUCT_STATUSES.contains(product.status())) {
                recheck(actor);
                throw business("SKU changes require a DRAFT or OFF_SALE product.");
            }
            SkuRecord current = skuRepository.findForUpdate(productId, skuId).orElse(null);
            if (current == null) {
                recheck(actor);
                throw skuNotFound();
            }
            if (current.version() != command.expectedVersion()) {
                throw conflict("SKU was changed by another request.");
            }
            NormalizedSpecs specs = normalizeSpecs(product.categoryId(), command.specs());
            NormalizedSku normalized = new NormalizedSku(
                    skuCode, barcode, specs.json(), sha256(specs.json()), salePrice, marketPrice,
                    command.weightGrams(), command.enabled() ? "ENABLED" : "DISABLED",
                    command.sortOrder(), specs.values());
            requireUnique(productId, skuId, normalized, actor);
            try {
                if (!skuRepository.update(
                        skuId, productId, normalized.skuCode(), normalized.barcode(),
                        normalized.specJson(), normalized.specHash(), normalized.salePrice(),
                        normalized.marketPrice(), normalized.weightGrams(), normalized.status(),
                        normalized.sortOrder(), command.expectedVersion())) {
                    throw conflict("SKU was changed by another request.");
                }
                skuRepository.deleteSpecs(skuId);
                skuRepository.insertSpecs(skuId, normalized.specs());
                bumpProduct(productId, command.expectedProductVersion(), command.actorUserId());
            } catch (DuplicateKeyException exception) {
                recheck(actor);
                throw conflict("SKU code, barcode, or specification combination already exists.");
            }
            var updated = requireDetail(productId, actor);
            recheck(actor);
            return updated;
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public void delete(
            long productId,
            long skuId,
            long expectedVersion,
            long expectedProductVersion,
            long actorUserId) {
        if (expectedVersion < 0 || expectedProductVersion < 0) {
            throw validation("version and productVersion must be greater than or equal to 0.");
        }
        try {
            long actor = authorize();
            if (actor != actorUserId) {
                throw denied();
            }
            ProductRecord product = productRepository.findForUpdate(productId).orElse(null);
            if (product == null) {
                recheck(actor);
                throw productNotFound();
            }
            if (product.version() != expectedProductVersion) {
                throw conflict("Product was changed by another request.");
            }
            if (!EDITABLE_PRODUCT_STATUSES.contains(product.status())) {
                recheck(actor);
                throw business("SKU changes require a DRAFT or OFF_SALE product.");
            }
            SkuRecord current = skuRepository.findForUpdate(productId, skuId).orElse(null);
            if (current == null) {
                recheck(actor);
                throw skuNotFound();
            }
            if (current.version() != expectedVersion) {
                throw conflict("SKU was changed by another request.");
            }
            if (!"DISABLED".equals(current.status())) {
                recheck(actor);
                throw business("Disable the SKU before deleting it.");
            }
            if (skuRepository.hasOrderReference(skuId)) {
                recheck(actor);
                throw business("A traded SKU cannot be deleted and must remain disabled.");
            }
            if (!skuRepository.softDelete(skuId, productId, expectedVersion)) {
                throw conflict("SKU was changed by another request.");
            }
            bumpProduct(productId, expectedProductVersion, actorUserId);
            recheck(actor);
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    private NormalizedSku normalize(
            long categoryId,
            String rawSkuCode,
            String rawBarcode,
            List<ProductSkuSpecCommand> rawSpecs,
            String rawSalePrice,
            String rawMarketPrice,
            Integer weightGrams,
            boolean enabled,
            Integer sortOrder) {
        String skuCode = normalizeSkuCode(rawSkuCode);
        String barcode = normalizeBarcode(rawBarcode);
        BigDecimal salePrice = normalizePrice(rawSalePrice, false, "salePrice");
        BigDecimal marketPrice = normalizePrice(rawMarketPrice, true, "marketPrice");
        if (weightGrams == null || weightGrams < 0) {
            throw validation("weightGrams must be greater than or equal to 0.");
        }
        if (sortOrder == null || sortOrder < 0) {
            throw validation("sort must be greater than or equal to 0.");
        }
        NormalizedSpecs specs = normalizeSpecs(categoryId, rawSpecs);
        return new NormalizedSku(
                skuCode,
                barcode,
                specs.json(),
                sha256(specs.json()),
                salePrice,
                marketPrice,
                weightGrams,
                enabled ? "ENABLED" : "DISABLED",
                sortOrder,
                specs.values());
    }

    private NormalizedSpecs normalizeSpecs(
            long categoryId, List<ProductSkuSpecCommand> rawSpecs) {
        List<SkuAttributeDefinition> definitions =
                skuRepository.findSkuAttributeDefinitions(categoryId);
        Map<Long, SkuAttributeDefinition> byId = new HashMap<>();
        definitions.forEach(definition -> byId.put(definition.attributeId(), definition));

        Map<Long, String> values = new HashMap<>();
        for (ProductSkuSpecCommand rawSpec : rawSpecs == null ? List.<ProductSkuSpecCommand>of() : rawSpecs) {
            if (rawSpec.attributeId() == null || rawSpec.attributeId() <= 0) {
                throw validation("specs.attributeId must be a positive integer.");
            }
            SkuAttributeDefinition definition = byId.get(rawSpec.attributeId());
            if (definition == null) {
                throw validation("Every SKU specification must belong to the product category SKU template.");
            }
            String value = normalizeSpecValue(definition, rawSpec.value());
            if (values.putIfAbsent(rawSpec.attributeId(), value) != null) {
                throw validation("SKU specifications cannot repeat an attribute.");
            }
        }
        for (SkuAttributeDefinition definition : definitions) {
            if (definition.required() && !values.containsKey(definition.attributeId())) {
                throw validation("All required SKU specifications must be provided.");
            }
        }

        List<SkuAttributeDefinition> orderedDefinitions = definitions.stream()
                .filter(definition -> values.containsKey(definition.attributeId()))
                .sorted(Comparator.comparingInt(SkuAttributeDefinition::sortOrder)
                        .thenComparingLong(SkuAttributeDefinition::attributeId))
                .toList();
        LinkedHashMap<String, String> canonical = new LinkedHashMap<>();
        List<SkuSpecValue> specValues = new ArrayList<>();
        for (SkuAttributeDefinition definition : orderedDefinitions) {
            String value = values.get(definition.attributeId());
            canonical.put(Long.toUnsignedString(definition.attributeId()), value);
            specValues.add(new SkuSpecValue(
                    definition.attributeId(),
                    "OPTION".equals(definition.valueType()) ? value : null,
                    value,
                    definition.sortOrder()));
        }
        try {
            return new NormalizedSpecs(
                    objectMapper.writeValueAsString(canonical), List.copyOf(specValues));
        } catch (JsonProcessingException exception) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "SKU specifications could not be encoded.");
        }
    }

    private String normalizeSpecValue(SkuAttributeDefinition definition, String rawValue) {
        String value = rawValue == null ? "" : rawValue.trim();
        if (value.isEmpty() || value.length() > 255) {
            throw validation("Each SKU specification must contain 1 to 255 characters.");
        }
        return switch (definition.valueType()) {
            case "OPTION" -> normalizeOption(definition.optionJson(), value);
            case "NUMBER" -> normalizeNumber(value);
            case "BOOLEAN" -> normalizeBoolean(value);
            case "TEXT" -> value;
            default -> throw validation("SKU specification has an unsupported attribute type.");
        };
    }

    private String normalizeOption(String optionJson, String value) {
        try {
            List<String> options = objectMapper.readValue(
                    optionJson == null ? "[]" : optionJson,
                    new TypeReference<List<String>>() { });
            if (!options.contains(value)) {
                throw validation("SKU option is not defined by its attribute.");
            }
            return value;
        } catch (JsonProcessingException exception) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "SKU attribute options could not be decoded.");
        }
    }

    private String normalizeNumber(String value) {
        try {
            String normalized = new BigDecimal(value).stripTrailingZeros().toPlainString();
            if (normalized.length() > 255) {
                throw validation("Numeric SKU specification is too long.");
            }
            return normalized;
        } catch (NumberFormatException exception) {
            throw validation("Numeric SKU specification must be a decimal number.");
        }
    }

    private String normalizeBoolean(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "true" -> "true";
            case "false" -> "false";
            default -> throw validation("Boolean SKU specification must be true or false.");
        };
    }

    private String normalizeSkuCode(String value) {
        String skuCode = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!SKU_CODE.matcher(skuCode).matches()) {
            throw validation("skuCode must match [A-Z0-9][A-Z0-9_-]{0,63}.");
        }
        return skuCode;
    }

    private String normalizeBarcode(String value) {
        if (value == null) {
            return null;
        }
        String barcode = value.trim();
        if (barcode.length() > 64) {
            throw validation("barcode must not exceed 64 characters.");
        }
        return barcode.isEmpty() ? null : barcode;
    }

    private BigDecimal normalizePrice(String value, boolean nullable, String field) {
        if (value == null || value.isBlank()) {
            if (nullable) {
                return null;
            }
            throw validation(field + " is required.");
        }
        String normalized = value.trim();
        if (!PRICE.matcher(normalized).matches()) {
            throw validation(field + " must be a decimal with at most 2 digits after the point.");
        }
        try {
            BigDecimal price = new BigDecimal(normalized);
            if (price.scale() > 2 || price.signum() < 0 || price.compareTo(MAX_PRICE) > 0) {
                throw validation(field + " must be between 0 and 9999999999.99 with at most 2 decimals.");
            }
            return price.setScale(2, RoundingMode.UNNECESSARY);
        } catch (NumberFormatException | ArithmeticException exception) {
            throw validation(field + " must be a decimal with at most 2 digits after the point.");
        }
    }

    private void requireUnique(long productId, long skuId, NormalizedSku normalized) {
        requireUnique(productId, skuId, normalized, 0);
    }

    private void requireUnique(long productId, long skuId, NormalizedSku normalized, long actor) {
        if (skuRepository.existsSkuCode(normalized.skuCode(), skuId)) {
            if (actor > 0) {
                recheck(actor);
            }
            throw conflict("SKU code already exists.");
        }
        if (normalized.barcode() != null && skuRepository.existsBarcode(normalized.barcode(), skuId)) {
            if (actor > 0) {
                recheck(actor);
            }
            throw conflict("SKU barcode already exists.");
        }
        if (skuRepository.existsSpecHash(productId, normalized.specHash(), skuId)) {
            if (actor > 0) {
                recheck(actor);
            }
            throw conflict("SKU specification combination already exists for this product.");
        }
    }

    private byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private void bumpProduct(long productId, long expectedVersion, long actorUserId) {
        if (!productRepository.bumpVersion(productId, expectedVersion, actorUserId)) {
            throw conflict("Product was changed by another request.");
        }
    }

    private ManagedProductDetail requireDetail(long productId) {
        return administrationRepository.findDetail(productId)
                .orElseThrow(this::productNotFound);
    }

    private ManagedProductDetail requireDetail(long productId, long actor) {
        var detail = administrationRepository.findDetail(productId).orElse(null);
        if (detail == null) {
            recheck(actor);
            throw productNotFound();
        }
        return detail;
    }

    private long authorize() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        if (!administrationRepository.mayManage(actor)) {
            throw denied();
        }
        return actor;
    }

    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current catalog permission is required.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Product administration is currently unavailable.");
    }

    private ApiException productNotFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Product was not found.");
    }

    private ApiException skuNotFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "SKU was not found.");
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }

    private ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }

    private ApiException business(String message) {
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }

    public record SkuMutationResult(long skuId, ManagedProductDetail product) {
    }

    private record NormalizedSpecs(String json, List<SkuSpecValue> values) {
    }

    private record NormalizedSku(
            String skuCode,
            String barcode,
            String specJson,
            byte[] specHash,
            BigDecimal salePrice,
            BigDecimal marketPrice,
            int weightGrams,
            String status,
            int sortOrder,
            List<SkuSpecValue> specs) {
    }
}
