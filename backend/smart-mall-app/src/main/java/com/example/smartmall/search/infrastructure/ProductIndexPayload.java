package com.example.smartmall.search.infrastructure;

import com.example.smartmall.search.domain.ProductIndexDocument;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.LinkedHashMap;
/** Canonical ES payload and equality used by writes and verified vector reuse. */
final class ProductIndexPayload {
    private ProductIndexPayload() { }
    static Map<String, Object> payload(ProductIndexDocument document) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("productId", document.productId());
        result.put("productNo", document.productNo());
        result.put("title", document.title());
        result.put("subtitle", document.subtitle());
        result.put("sellingPoints", document.sellingPoints());
        result.put("description", document.description());
        if (document.brandId() != null) {
            result.put("brandId", document.brandId());
        }
        result.put("brandName", document.brandName());
        result.put("categoryId", document.categoryId());
        result.put("categoryPath", document.categoryPath());
        result.put("attributes", document.attributes().stream().map(attribute -> Map.of(
                "code", attribute.code(), "name", attribute.name(), "value", attribute.value())).toList());
        result.put("skuSummaries", document.skuSummaries().stream().map(sku -> Map.of(
                "skuId", sku.skuId(), "code", sku.code(), "price", sku.price(), "specs", sku.specs())).toList());
        result.put("priceMin", document.priceMin());
        result.put("priceMax", document.priceMax());
        result.put("stockAvailable", document.stockAvailable());
        result.put("status", document.status());
        result.put("version", document.version());
        result.put("updatedAt", document.updatedAt().toString());
        // Elasticsearch dense_vector stores float32 values.
        result.put("embedding", document.embedding().stream().map(Double::floatValue).toList());
        return result;
    }

    static boolean equivalent(JsonNode expected, JsonNode actual, boolean vector) {
        if (expected.isNumber() && actual.isNumber()) {
            return vector ? Float.compare(expected.floatValue(), actual.floatValue()) == 0
                    : expected.decimalValue().compareTo(actual.decimalValue()) == 0;
        }
        if (expected.isObject() && actual.isObject()) {
            if (expected.size() != actual.size()) { return false; }
            var fields = expected.fields();
            while (fields.hasNext()) {
                var field = fields.next();
                if (!actual.has(field.getKey()) || !equivalent(field.getValue(), actual.get(field.getKey()),
                        "embedding".equals(field.getKey()))) {
                    return false;
                }
            }
            return true;
        }
        if (expected.isArray() && actual.isArray()) {
            if (expected.size() != actual.size()) { return false; }
            for (int i = 0; i < expected.size(); i++) {
                if (!equivalent(expected.get(i), actual.get(i), vector)) { return false; }
            }
            return true;
        }
        return expected.equals(actual);
    }

}
