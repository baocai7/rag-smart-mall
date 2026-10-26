package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.PublicProductDetail;
import com.example.smartmall.catalog.domain.PublicProductDetail.PublicProductAttribute;
import com.example.smartmall.catalog.domain.PublicProductDetail.PublicProductSku;
import com.example.smartmall.catalog.domain.PublicProductDetail.PublicProductSpecAxis;
import com.example.smartmall.catalog.domain.PublicProductPage;
import com.example.smartmall.catalog.domain.PublicProductQuery;
import com.example.smartmall.catalog.domain.PublicProductRepository;
import com.example.smartmall.catalog.domain.PublicProductSummary;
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

    private static final String PUBLIC_LIST_ELIGIBLE_FROM = """
            FROM mall_product p
            JOIN mall_category c
              ON c.id = p.category_id
             AND c.status = 'ENABLED'
             AND c.deleted_at IS NULL
            LEFT JOIN mall_brand b ON b.id = p.brand_id
            WHERE p.status = 'ON_SALE'
              AND p.deleted_at IS NULL
              AND EXISTS (
                SELECT 1 FROM mall_sku enabled_sku
                WHERE enabled_sku.product_id = p.id
                  AND enabled_sku.status = 'ENABLED' AND enabled_sku.deleted_at IS NULL
              )
            """;

    private static final String PUBLIC_LIST_FROM = """
            FROM mall_product p
            JOIN mall_category c
              ON c.id = p.category_id
             AND c.status = 'ENABLED'
             AND c.deleted_at IS NULL
            LEFT JOIN mall_brand b ON b.id = p.brand_id
            JOIN (
              SELECT product_id, MIN(sale_price) AS min_price
              FROM mall_sku
              WHERE status = 'ENABLED' AND deleted_at IS NULL
              GROUP BY product_id
            ) sku_price ON sku_price.product_id = p.id
            WHERE p.status = 'ON_SALE'
              AND p.deleted_at IS NULL
            """;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public JdbcPublicProductRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public PublicProductPage findPage(PublicProductQuery query) {
        SqlFilter filter = buildListFilter(query);
        boolean priceFiltered = query.minPrice() != null || query.maxPrice() != null;
        boolean priceOrdered = query.sort() != PublicProductQuery.Sort.CATALOG;
        boolean needsPriceBeforePaging = priceFiltered || priceOrdered;
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) " + (priceFiltered ? PUBLIC_LIST_FROM : PUBLIC_LIST_ELIGIBLE_FROM) + filter.sql(),
                Long.class,
                filter.arguments().toArray());

        // Materialize the bounded page before cover/default-SKU projections. Price filters
        // and ordering still use the minimum over every enabled SKU in the whole match set.
        String pageSelection = "SELECT p.id" + (needsPriceBeforePaging ? ", sku_price.min_price" : "")
                + " " + (needsPriceBeforePaging ? PUBLIC_LIST_FROM : PUBLIC_LIST_ELIGIBLE_FROM)
                + filter.sql() + orderBy(query.sort(), "sku_price.min_price") + " LIMIT ? OFFSET ?";
        String minimumPrice = needsPriceBeforePaging ? "page_ids.min_price" : """
                (SELECT MIN(price_sku.sale_price) FROM mall_sku price_sku
                 WHERE price_sku.product_id = p.id AND price_sku.status = 'ENABLED'
                   AND price_sku.deleted_at IS NULL)
                """;
        String listSql = """
                SELECT p.id,
                       p.title,
                       COALESCE(b.name, '') AS brand_name,
                       %s AS min_price,
                       p.category_id,
                       c.name AS category_name,
                       COALESCE(p.subtitle, '') AS subtitle,
                       (SELECT pm.file_id
                        FROM mall_product_media pm
                        JOIN sys_file_object f ON f.id = pm.file_id
                        WHERE pm.product_id = p.id
                          AND pm.media_type = 'IMAGE'
                          AND f.biz_type = 'PRODUCT_MEDIA'
                          AND f.status = 'ACTIVE'
                          AND f.deleted_at IS NULL
                        ORDER BY pm.is_main DESC, pm.sort_order, pm.id
                        LIMIT 1) AS cover_file_id,
                       (SELECT s.id
                        FROM mall_sku s
                        WHERE s.product_id = p.id
                          AND s.status = 'ENABLED'
                          AND s.deleted_at IS NULL
                          AND EXISTS (
                            SELECT 1
                            FROM mall_inventory i
                            JOIN mall_warehouse w
                              ON w.id = i.warehouse_id AND w.status = 'ENABLED'
                            WHERE i.sku_id = s.id AND i.available_qty > 0
                          )
                        ORDER BY s.sort_order, s.id
                        LIMIT 1) AS default_sku_id
                FROM (%s) page_ids
                JOIN mall_product p ON p.id = page_ids.id
                JOIN mall_category c ON c.id = p.category_id
                LEFT JOIN mall_brand b ON b.id = p.brand_id
                """.formatted(minimumPrice, pageSelection) + orderBy(query.sort(), "page_ids.min_price");
        List<Object> listArguments = new ArrayList<>(filter.arguments());
        listArguments.add(query.size());
        listArguments.add((long) (query.page() - 1) * query.size());
        List<PublicProductSummary> items = jdbcTemplate.query(
                listSql,
                (resultSet, rowNumber) -> toSummary(resultSet),
                listArguments.toArray());
        return new PublicProductPage(items, total == null ? 0 : total, query.page(), query.size());
    }

    @Override
    public List<PublicProductSummary> findSummariesByIds(List<Long> productIds) {
        if (productIds == null || productIds.size() > 100
                || productIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new IllegalArgumentException("Card enrichment requires at most 100 positive IDs.");
        }
        if (productIds.isEmpty()) { return List.of(); }
        String placeholders = String.join(",", Collections.nCopies(productIds.size(), "?"));
        return jdbcTemplate.query("""
                SELECT p.id, p.title, COALESCE(b.name, '') AS brand_name,
                       MIN(valid_sku.sale_price) AS min_price, p.category_id, c.name AS category_name,
                       COALESCE(p.subtitle, '') AS subtitle,
                       (SELECT pm.file_id FROM mall_product_media pm
                        JOIN sys_file_object f ON f.id = pm.file_id
                        WHERE pm.product_id = p.id AND pm.media_type = 'IMAGE'
                          AND f.biz_type = 'PRODUCT_MEDIA' AND f.status = 'ACTIVE' AND f.deleted_at IS NULL
                        ORDER BY pm.is_main DESC, pm.sort_order, pm.id LIMIT 1) AS cover_file_id,
                       (SELECT s.id FROM mall_sku s
                        WHERE s.product_id = p.id AND s.status = 'ENABLED' AND s.deleted_at IS NULL
                          AND EXISTS (SELECT 1 FROM mall_inventory i
                            JOIN mall_warehouse w ON w.id = i.warehouse_id AND w.status = 'ENABLED'
                            WHERE i.sku_id = s.id AND i.available_qty > 0)
                        ORDER BY s.sort_order, s.id LIMIT 1) AS default_sku_id
                FROM mall_product p
                JOIN mall_category c ON c.id = p.category_id AND c.status = 'ENABLED' AND c.deleted_at IS NULL
                LEFT JOIN mall_brand b ON b.id = p.brand_id AND b.status = 'ENABLED' AND b.deleted_at IS NULL
                JOIN mall_sku valid_sku ON valid_sku.product_id = p.id
                  AND valid_sku.status = 'ENABLED' AND valid_sku.deleted_at IS NULL
                WHERE p.status = 'ON_SALE' AND p.deleted_at IS NULL AND p.id IN (
                """ + placeholders + ") GROUP BY p.id, p.title, b.name, p.category_id, c.name, p.subtitle",
                (resultSet, rowNumber) -> toSummary(resultSet), productIds.toArray());
    }

    @Override
    public List<PublicProductSummary> findGuideEligibleByIds(List<Long> productIds, String categoryId,
            BigDecimal budgetMin, BigDecimal budgetMax, Map<String, String> specs,
            List<String> excludeBrands, boolean onlyInStock) {
        if (productIds.isEmpty()) return List.of();
        if (productIds.size() > 100 || productIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new IllegalArgumentException("Guide eligibility must use bounded candidate IDs.");
        }
        List<Object> args = new ArrayList<>(productIds);
        StringBuilder sku = new StringBuilder("s.product_id IN ("
                + String.join(",", Collections.nCopies(productIds.size(), "?"))
                + ") AND s.status='ENABLED' AND s.deleted_at IS NULL");
        if (budgetMin != null) { sku.append(" AND s.sale_price>=?"); args.add(budgetMin); }
        if (budgetMax != null) { sku.append(" AND s.sale_price<=?"); args.add(budgetMax); }
        specs.forEach((code, value) -> {
            sku.append(" AND BINARY JSON_UNQUOTE(JSON_EXTRACT(s.spec_json,?))=BINARY ?");
            args.add("$.\"" + code + "\""); args.add(value);
        });
        if (onlyInStock) sku.append("""
                 AND EXISTS (SELECT 1 FROM mall_inventory i JOIN mall_warehouse w ON w.id=i.warehouse_id
                   WHERE i.sku_id=s.id AND i.available_qty>0 AND w.status='ENABLED')
                """);
        StringBuilder product = new StringBuilder("p.status='ON_SALE' AND p.deleted_at IS NULL"
                + " AND (p.brand_id IS NULL OR (b.status='ENABLED' AND b.deleted_at IS NULL))");
        if (categoryId != null) { product.append(" AND p.category_id=?"); args.add(Long.parseLong(categoryId)); }
        if (!excludeBrands.isEmpty()) {
            product.append(" AND (b.id IS NULL OR BINARY b.name NOT IN (")
                    .append(String.join(",", Collections.nCopies(excludeBrands.size(), "?"))).append("))");
            args.addAll(excludeBrands);
        }
        // All hard constraints apply to the same SKU. No keyword/whole-catalog fallback is possible.
        return jdbcTemplate.query("""
                WITH eligible_skus AS (
                  SELECT s.id,s.product_id,s.sale_price,
                    ROW_NUMBER() OVER (PARTITION BY s.product_id ORDER BY s.sale_price,s.sort_order,s.id) AS rn
                  FROM mall_sku s WHERE
                """ + sku + """
                ) SELECT p.id,p.title,COALESCE(b.name,'') AS brand_name,s.sale_price AS min_price,
                    p.category_id,c.name AS category_name,COALESCE(p.subtitle,'') AS subtitle,
                    (SELECT pm.file_id FROM mall_product_media pm
                     JOIN sys_file_object f ON f.id=pm.file_id
                     WHERE pm.product_id=p.id AND pm.media_type='IMAGE'
                       AND f.biz_type='PRODUCT_MEDIA' AND f.status='ACTIVE' AND f.deleted_at IS NULL
                     ORDER BY pm.is_main DESC,pm.sort_order,pm.id LIMIT 1) AS cover_file_id,
                    s.id AS default_sku_id
                  FROM eligible_skus s JOIN mall_product p ON p.id=s.product_id
                  JOIN mall_category c ON c.id=p.category_id AND c.status='ENABLED' AND c.deleted_at IS NULL
                  LEFT JOIN mall_brand b ON b.id=p.brand_id
                  WHERE s.rn=1 AND
                """ + product, (rs, row) -> toSummary(rs), args.toArray());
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

    private SqlFilter buildListFilter(PublicProductQuery query) {
        StringBuilder sql = new StringBuilder();
        List<Object> arguments = new ArrayList<>();
        if (query.categoryId() != null) {
            sql.append("""
                    AND EXISTS (
                      SELECT 1
                      FROM mall_category root
                      WHERE root.id = ?
                        AND root.status = 'ENABLED'
                        AND root.deleted_at IS NULL
                        AND (c.id = root.id OR c.path LIKE CONCAT(
                          root.path, CAST(root.id AS CHAR), '/%'))
                    )
                    """);
            arguments.add(query.categoryId());
        }
        if (query.brand() != null) {
            sql.append("""
                    AND b.name = ?
                    AND b.status = 'ENABLED'
                    AND b.deleted_at IS NULL
                    """);
            arguments.add(query.brand());
        }
        if (query.minPrice() != null) {
            sql.append("AND sku_price.min_price >= ?\n");
            arguments.add(query.minPrice());
        }
        if (query.maxPrice() != null) {
            sql.append("AND sku_price.min_price <= ?\n");
            arguments.add(query.maxPrice());
        }
        return new SqlFilter(sql.toString(), List.copyOf(arguments));
    }

    private String orderBy(PublicProductQuery.Sort sort, String minimumPrice) {
        return switch (sort) {
            case PRICE_ASC -> " ORDER BY " + minimumPrice + " ASC, p.id DESC";
            case PRICE_DESC -> " ORDER BY " + minimumPrice + " DESC, p.id DESC";
            case CATALOG -> " ORDER BY p.updated_at DESC, p.id DESC";
        };
    }

    private PublicProductSummary toSummary(ResultSet resultSet) throws SQLException {
        long coverFileId = resultSet.getLong("cover_file_id");
        Long nullableCoverFileId = resultSet.wasNull() ? null : coverFileId;
        long defaultSkuId = resultSet.getLong("default_sku_id");
        Long nullableDefaultSkuId = resultSet.wasNull() ? null : defaultSkuId;
        return new PublicProductSummary(
                resultSet.getLong("id"),
                resultSet.getString("title"),
                resultSet.getString("brand_name"),
                resultSet.getBigDecimal("min_price"),
                nullableCoverFileId,
                resultSet.getLong("category_id"),
                resultSet.getString("category_name"),
                resultSet.getString("subtitle"),
                nullableDefaultSkuId);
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

    private record SqlFilter(String sql, List<Object> arguments) {
    }
}
