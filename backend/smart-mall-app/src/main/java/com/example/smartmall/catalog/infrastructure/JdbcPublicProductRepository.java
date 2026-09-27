package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.PublicProductDetail;
import com.example.smartmall.catalog.domain.PublicProductDetail.PublicProductAttribute;
import com.example.smartmall.catalog.domain.PublicProductDetail.PublicProductSku;
import com.example.smartmall.catalog.domain.PublicProductDetail.PublicProductSpecAxis;
import com.example.smartmall.catalog.domain.PublicProductRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcPublicProductRepository implements PublicProductRepository {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public JdbcPublicProductRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public Optional<PublicProductDetail> findDetail(long productId) {
        List<ProductRow> rows = jdbcTemplate.query("""
                SELECT p.id,
                       p.title,
                       p.subtitle,
                       p.selling_points,
                       p.detail_html,
                       p.service_policy,
                       p.category_id,
                       c.name AS category_name,
                       COALESCE(b.name, '') AS brand_name
                FROM mall_product p
                JOIN mall_category c ON c.id = p.category_id
                LEFT JOIN mall_brand b ON b.id = p.brand_id
                WHERE p.id = ?
                  AND p.status = 'ON_SALE'
                  AND p.deleted_at IS NULL
                """, (resultSet, rowNumber) -> toProductRow(resultSet), productId);
        if (rows.isEmpty()) {
            return Optional.empty();
        }

        ProductRow product = rows.getFirst();
        List<Long> imageFileIds = findImageFileIds(productId);
        List<SkuRow> skuRows = findSkus(productId);
        Map<Long, LinkedHashMap<String, String>> specsBySku = findSkuSpecs(productId);
        List<PublicProductSku> skus = skuRows.stream()
                .map(row -> new PublicProductSku(
                        row.id(),
                        row.code(),
                        immutableSpecs(specsBySku.get(row.id())),
                        row.price(),
                        row.stockHint()))
                .toList();

        return Optional.of(new PublicProductDetail(
                product.id(),
                product.title(),
                product.subtitle(),
                product.brand(),
                product.categoryId(),
                product.categoryName(),
                product.sellingPoints(),
                product.description(),
                product.servicePolicy(),
                imageFileIds,
                findAttributes(productId),
                skus,
                buildAxes(skus)));
    }

    private List<Long> findImageFileIds(long productId) {
        return jdbcTemplate.queryForList("""
                SELECT pm.file_id
                FROM mall_product_media pm
                JOIN sys_file_object f ON f.id = pm.file_id
                WHERE pm.product_id = ?
                  AND pm.media_type = 'IMAGE'
                  AND f.biz_type = 'PRODUCT_MEDIA'
                  AND f.status = 'ACTIVE'
                  AND f.deleted_at IS NULL
                ORDER BY pm.is_main DESC, pm.sort_order, pm.id
                """, Long.class, productId);
    }

    private List<SkuRow> findSkus(long productId) {
        return jdbcTemplate.query("""
                SELECT s.id,
                       s.sku_code,
                       s.sale_price,
                       COALESCE(SUM(CASE
                         WHEN w.status = 'ENABLED' THEN i.available_qty
                         ELSE 0
                       END), 0) AS stock_hint
                FROM mall_sku s
                LEFT JOIN mall_inventory i ON i.sku_id = s.id
                LEFT JOIN mall_warehouse w ON w.id = i.warehouse_id
                WHERE s.product_id = ?
                  AND s.status = 'ENABLED'
                  AND s.deleted_at IS NULL
                GROUP BY s.id, s.sku_code, s.sale_price, s.sort_order
                ORDER BY s.sort_order, s.id
                """, (resultSet, rowNumber) -> new SkuRow(
                resultSet.getLong("id"),
                resultSet.getString("sku_code"),
                resultSet.getBigDecimal("sale_price"),
                resultSet.getLong("stock_hint")), productId);
    }

    private Map<Long, LinkedHashMap<String, String>> findSkuSpecs(long productId) {
        Map<Long, LinkedHashMap<String, String>> result = new LinkedHashMap<>();
        jdbcTemplate.query("""
                SELECT ss.sku_id, a.name AS attribute_name, ss.value_text
                FROM mall_sku_spec ss
                JOIN mall_sku s ON s.id = ss.sku_id
                JOIN mall_attribute a ON a.id = ss.attribute_id
                WHERE s.product_id = ?
                  AND s.status = 'ENABLED'
                  AND s.deleted_at IS NULL
                ORDER BY ss.sort_order, a.name, a.attribute_code, ss.attribute_id, ss.sku_id
                """, (RowCallbackHandler) resultSet -> result
                        .computeIfAbsent(resultSet.getLong("sku_id"), ignored -> new LinkedHashMap<>())
                        .put(resultSet.getString("attribute_name"),
                                resultSet.getString("value_text")), productId);
        return result;
    }

    private List<PublicProductAttribute> findAttributes(long productId) {
        return jdbcTemplate.query("""
                SELECT a.name,
                       a.value_type,
                       a.unit,
                       pa.value_text,
                       pa.value_num,
                       pa.value_bool,
                       pa.option_code
                FROM mall_product_attribute pa
                JOIN mall_attribute a ON a.id = pa.attribute_id
                WHERE pa.product_id = ?
                  AND a.status = 'ENABLED'
                ORDER BY pa.sort_order, a.name, a.attribute_code, a.id, pa.id
                """, (resultSet, rowNumber) -> new PublicProductAttribute(
                resultSet.getString("name"), formatAttributeValue(resultSet)), productId);
    }

    private ProductRow toProductRow(ResultSet resultSet) throws SQLException {
        return new ProductRow(
                resultSet.getLong("id"),
                resultSet.getString("title"),
                valueOrEmpty(resultSet.getString("subtitle")),
                resultSet.getString("brand_name"),
                resultSet.getLong("category_id"),
                resultSet.getString("category_name"),
                parseSellingPoints(resultSet.getString("selling_points")),
                valueOrEmpty(resultSet.getString("detail_html")),
                valueOrEmpty(resultSet.getString("service_policy")));
    }

    private List<String> parseSellingPoints(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            JsonNode node = objectMapper.readTree(json);
            if (!node.isArray()) {
                throw new IllegalStateException("Published product selling_points must be an array.");
            }
            List<String> points = new ArrayList<>();
            node.forEach(item -> {
                if (item.isTextual() && !item.textValue().isBlank()) {
                    points.add(item.textValue());
                }
            });
            return List.copyOf(points);
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to read published product selling_points.", exception);
        }
    }

    private String formatAttributeValue(ResultSet resultSet) throws SQLException {
        String type = resultSet.getString("value_type");
        return switch (type) {
            case "NUMBER" -> formatNumber(resultSet.getBigDecimal("value_num"),
                    resultSet.getString("unit"));
            case "BOOLEAN" -> resultSet.getBoolean("value_bool") ? "是" : "否";
            case "OPTION" -> firstNonBlank(
                    resultSet.getString("value_text"), resultSet.getString("option_code"));
            default -> valueOrEmpty(resultSet.getString("value_text"));
        };
    }

    private String formatNumber(BigDecimal value, String unit) {
        if (value == null) {
            return "";
        }
        String number = value.stripTrailingZeros().toPlainString();
        return unit == null || unit.isBlank() ? number : number + " " + unit;
    }

    private String firstNonBlank(String first, String second) {
        return first != null && !first.isBlank() ? first : valueOrEmpty(second);
    }

    private String valueOrEmpty(String value) {
        return value == null ? "" : value;
    }

    private Map<String, String> immutableSpecs(Map<String, String> specs) {
        if (specs == null || specs.isEmpty()) {
            return Map.of();
        }
        return Collections.unmodifiableMap(new LinkedHashMap<>(specs));
    }

    private List<PublicProductSpecAxis> buildAxes(List<PublicProductSku> skus) {
        Map<String, LinkedHashSet<String>> valuesByAxis = new LinkedHashMap<>();
        for (PublicProductSku sku : skus) {
            sku.specs().forEach((name, value) -> valuesByAxis
                    .computeIfAbsent(name, ignored -> new LinkedHashSet<>())
                    .add(value));
        }
        return valuesByAxis.entrySet().stream()
                .map(entry -> new PublicProductSpecAxis(
                        entry.getKey(), List.copyOf(entry.getValue())))
                .toList();
    }

    private record ProductRow(
            long id,
            String title,
            String subtitle,
            String brand,
            long categoryId,
            String categoryName,
            List<String> sellingPoints,
            String description,
            String servicePolicy) {
    }

    private record SkuRow(long id, String code, BigDecimal price, long stockHint) {
    }
}
