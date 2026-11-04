package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.ManagedProductDetail;
import com.example.smartmall.catalog.domain.ManagedProductDetail.ManagedProductMedia;
import com.example.smartmall.catalog.domain.ManagedProductDetail.ManagedProductSku;
import com.example.smartmall.catalog.domain.ManagedProductDetail.ManagedProductSpecAxis;
import com.example.smartmall.catalog.domain.ManagedProductPage;
import com.example.smartmall.catalog.domain.ManagedProductQuery;
import com.example.smartmall.catalog.domain.ManagedProductSummary;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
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
public class JdbcProductAdministrationRepository implements ProductAdministrationRepository {

    private static final String MANAGED_LIST_FROM = """
            FROM mall_product p
            JOIN mall_category c ON c.id = p.category_id
            LEFT JOIN mall_brand b ON b.id = p.brand_id
            LEFT JOIN (
              SELECT product_id,
                     COUNT(*) AS sku_count,
                     MIN(sale_price) AS min_price
              FROM mall_sku
              WHERE deleted_at IS NULL
              GROUP BY product_id
            ) sku_summary ON sku_summary.product_id = p.id
            WHERE p.deleted_at IS NULL
            """;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public JdbcProductAdministrationRepository(
            JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean mayManage(long actor) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                    JOIN sys_user_role ur ON ur.user_id=u.id
                    JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=r.id
                    JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='catalog:manage'
                    WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actor));
    }

    @Override
    public ManagedProductPage findPage(ManagedProductQuery query) {
        SqlFilter filter = buildFilter(query);
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) " + MANAGED_LIST_FROM + filter.sql(),
                Long.class,
                filter.arguments().toArray());

        String listSql = """
                SELECT p.id,
                       p.product_no,
                       p.title,
                       COALESCE(b.name, '') AS brand_name,
                       p.category_id,
                       c.name AS category_name,
                       COALESCE(sku_summary.sku_count, 0) AS sku_count,
                       p.status,
                       p.version,
                       p.search_version,
                       p.updated_at,
                       COALESCE(sku_summary.min_price, 0.00) AS min_price,
                       (SELECT pm.file_id
                        FROM mall_product_media pm
                        JOIN sys_file_object f ON f.id = pm.file_id
                        WHERE pm.product_id = p.id
                          AND pm.media_type = 'IMAGE'
                          AND f.biz_type = 'PRODUCT_MEDIA'
                          AND f.status = 'ACTIVE'
                          AND f.deleted_at IS NULL
                        ORDER BY pm.is_main DESC, pm.sort_order, pm.id
                        LIMIT 1) AS cover_file_id
                """ + MANAGED_LIST_FROM + filter.sql()
                + " ORDER BY p.updated_at DESC, p.id DESC LIMIT ? OFFSET ?";
        List<Object> arguments = new ArrayList<>(filter.arguments());
        arguments.add(query.size());
        arguments.add((long) (query.page() - 1) * query.size());
        List<ManagedProductSummary> items = jdbcTemplate.query(
                listSql,
                (resultSet, rowNumber) -> toSummary(resultSet),
                arguments.toArray());
        return new ManagedProductPage(
                items, total == null ? 0 : total, query.page(), query.size());
    }

    @Override
    public Optional<ManagedProductDetail> findDetail(long productId) {
        List<ProductRow> rows = jdbcTemplate.query("""
                SELECT p.id,
                       p.product_no,
                       p.title,
                       p.subtitle,
                       p.selling_points,
                       p.detail_html,
                       p.service_policy,
                       p.category_id,
                       c.name AS category_name,
                       p.brand_id,
                       COALESCE(b.name, '') AS brand_name,
                       p.status,
                       p.version,
                       p.search_version,
                       p.published_at,
                       p.updated_at
                FROM mall_product p
                JOIN mall_category c ON c.id = p.category_id
                LEFT JOIN mall_brand b ON b.id = p.brand_id
                WHERE p.id = ? AND p.deleted_at IS NULL
                """, (resultSet, rowNumber) -> toProductRow(resultSet), productId);
        if (rows.isEmpty()) {
            return Optional.empty();
        }

        ProductRow product = rows.getFirst();
        List<ManagedProductMedia> media = findMedia(productId);
        List<SkuRow> skuRows = findSkus(productId);
        Map<Long, LinkedHashMap<String, String>> specsBySku = findSkuSpecs(productId);
        List<ManagedProductSku> skus = skuRows.stream()
                .map(row -> new ManagedProductSku(
                        row.id(),
                        row.code(),
                        row.barcode(),
                        immutableSpecs(specsBySku.get(row.id())),
                        row.price(),
                        row.marketPrice(),
                        row.weightGrams(),
                        row.stockHint(),
                        row.onSale(),
                        row.version()))
                .toList();
        return Optional.of(new ManagedProductDetail(
                product.id(),
                product.productNo(),
                product.title(),
                product.subtitle(),
                product.brandId(),
                product.brand(),
                product.categoryId(),
                product.categoryName(),
                product.sellingPoints(),
                product.description(),
                product.servicePolicy(),
                product.status(),
                product.mysqlVersion(),
                product.esVersion(),
                product.publishedAt(),
                product.updatedAt(),
                media,
                skus,
                buildAxes(skus)));
    }

    private List<ManagedProductMedia> findMedia(long productId) {
        return jdbcTemplate.query("""
                SELECT pm.file_id,
                       pm.media_type,
                       pm.is_main,
                       pm.sort_order,
                       COALESCE(pm.alt_text, '') AS alt_text
                FROM mall_product_media pm
                JOIN sys_file_object f ON f.id = pm.file_id
                WHERE pm.product_id = ?
                  AND f.biz_type = 'PRODUCT_MEDIA'
                  AND f.status = 'ACTIVE'
                  AND f.deleted_at IS NULL
                ORDER BY pm.is_main DESC, pm.sort_order, pm.id
                """, (resultSet, rowNumber) -> new ManagedProductMedia(
                resultSet.getLong("file_id"),
                resultSet.getString("media_type"),
                resultSet.getBoolean("is_main"),
                resultSet.getInt("sort_order"),
                resultSet.getString("alt_text")), productId);
    }

    private List<SkuRow> findSkus(long productId) {
        return jdbcTemplate.query("""
                SELECT s.id,
                       s.sku_code,
                       COALESCE(s.barcode, '') AS barcode,
                       s.sale_price,
                       s.market_price,
                       s.weight_grams,
                       s.status,
                       s.version,
                       COALESCE(SUM(CASE
                         WHEN w.status = 'ENABLED' THEN i.available_qty
                         ELSE 0
                       END), 0) AS stock_hint
                FROM mall_sku s
                LEFT JOIN mall_inventory i ON i.sku_id = s.id
                LEFT JOIN mall_warehouse w ON w.id = i.warehouse_id
                WHERE s.product_id = ? AND s.deleted_at IS NULL
                GROUP BY s.id, s.sku_code, s.barcode, s.sale_price, s.market_price,
                         s.weight_grams, s.status, s.version, s.sort_order
                ORDER BY s.sort_order, s.id
                """, (resultSet, rowNumber) -> new SkuRow(
                resultSet.getLong("id"),
                resultSet.getString("sku_code"),
                resultSet.getString("barcode"),
                resultSet.getBigDecimal("sale_price"),
                resultSet.getBigDecimal("market_price"),
                resultSet.getInt("weight_grams"),
                resultSet.getLong("stock_hint"),
                "ENABLED".equals(resultSet.getString("status")),
                resultSet.getInt("version")), productId);
    }

    private Map<Long, LinkedHashMap<String, String>> findSkuSpecs(long productId) {
        Map<Long, LinkedHashMap<String, String>> result = new LinkedHashMap<>();
        jdbcTemplate.query("""
                SELECT ss.sku_id, a.name AS attribute_name, ss.value_text
                FROM mall_sku_spec ss
                JOIN mall_sku s ON s.id = ss.sku_id
                JOIN mall_attribute a ON a.id = ss.attribute_id
                WHERE s.product_id = ? AND s.deleted_at IS NULL
                ORDER BY ss.sort_order, a.name, a.attribute_code, ss.attribute_id, ss.sku_id
                """, (RowCallbackHandler) resultSet -> result
                .computeIfAbsent(resultSet.getLong("sku_id"), ignored -> new LinkedHashMap<>())
                .put(resultSet.getString("attribute_name"),
                        resultSet.getString("value_text")), productId);
        return result;
    }

    private ProductRow toProductRow(ResultSet resultSet) throws SQLException {
        long brandId = resultSet.getLong("brand_id");
        Long nullableBrandId = resultSet.wasNull() ? null : brandId;
        var publishedAt = resultSet.getTimestamp("published_at");
        return new ProductRow(
                resultSet.getLong("id"),
                resultSet.getString("product_no"),
                resultSet.getString("title"),
                valueOrEmpty(resultSet.getString("subtitle")),
                nullableBrandId,
                resultSet.getString("brand_name"),
                resultSet.getLong("category_id"),
                resultSet.getString("category_name"),
                parseSellingPoints(resultSet.getString("selling_points")),
                valueOrEmpty(resultSet.getString("detail_html")),
                valueOrEmpty(resultSet.getString("service_policy")),
                resultSet.getString("status"),
                resultSet.getInt("version"),
                resultSet.getLong("search_version"),
                publishedAt == null ? null : publishedAt.toLocalDateTime(),
                resultSet.getTimestamp("updated_at").toLocalDateTime());
    }

    private List<String> parseSellingPoints(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            JsonNode node = objectMapper.readTree(json);
            if (!node.isArray()) {
                throw new IllegalStateException("Product selling_points must be an array.");
            }
            List<String> points = new ArrayList<>();
            node.forEach(item -> {
                if (item.isTextual() && !item.textValue().isBlank()) {
                    points.add(item.textValue());
                }
            });
            return List.copyOf(points);
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to read product selling_points.", exception);
        }
    }

    private Map<String, String> immutableSpecs(Map<String, String> specs) {
        if (specs == null || specs.isEmpty()) {
            return Map.of();
        }
        return Collections.unmodifiableMap(new LinkedHashMap<>(specs));
    }

    private List<ManagedProductSpecAxis> buildAxes(List<ManagedProductSku> skus) {
        Map<String, LinkedHashSet<String>> valuesByAxis = new LinkedHashMap<>();
        for (ManagedProductSku sku : skus) {
            sku.specs().forEach((name, value) -> valuesByAxis
                    .computeIfAbsent(name, ignored -> new LinkedHashSet<>())
                    .add(value));
        }
        return valuesByAxis.entrySet().stream()
                .map(entry -> new ManagedProductSpecAxis(
                        entry.getKey(), List.copyOf(entry.getValue())))
                .toList();
    }

    private String valueOrEmpty(String value) {
        return value == null ? "" : value;
    }

    private SqlFilter buildFilter(ManagedProductQuery query) {
        StringBuilder sql = new StringBuilder();
        List<Object> arguments = new ArrayList<>();
        if (query.keyword() != null) {
            sql.append("""
                    AND LOCATE(LOWER(?), LOWER(CONCAT_WS(' ',
                      p.title, p.product_no, COALESCE(b.name, ''), CAST(p.id AS CHAR)))) > 0
                    """);
            arguments.add(query.keyword());
        }
        if (query.categoryId() != null) {
            sql.append("""
                    AND EXISTS (
                      SELECT 1
                      FROM mall_category root
                      WHERE root.id = ?
                        AND root.deleted_at IS NULL
                        AND (c.id = root.id OR c.path LIKE CONCAT(
                          root.path, CAST(root.id AS CHAR), '/%'))
                    )
                    """);
            arguments.add(query.categoryId());
        }
        if (query.status() != null) {
            sql.append("AND p.status = ?\n");
            arguments.add(query.status().name());
        }
        return new SqlFilter(sql.toString(), List.copyOf(arguments));
    }

    private ManagedProductSummary toSummary(ResultSet resultSet) throws SQLException {
        long coverFileId = resultSet.getLong("cover_file_id");
        Long nullableCoverFileId = resultSet.wasNull() ? null : coverFileId;
        return new ManagedProductSummary(
                resultSet.getLong("id"),
                resultSet.getString("product_no"),
                resultSet.getString("title"),
                resultSet.getString("brand_name"),
                nullableCoverFileId,
                resultSet.getLong("category_id"),
                resultSet.getString("category_name"),
                resultSet.getLong("sku_count"),
                resultSet.getString("status"),
                resultSet.getInt("version"),
                resultSet.getLong("search_version"),
                resultSet.getTimestamp("updated_at").toLocalDateTime(),
                resultSet.getBigDecimal("min_price"));
    }

    private record SqlFilter(String sql, List<Object> arguments) {
    }

    private record ProductRow(
            long id,
            String productNo,
            String title,
            String subtitle,
            Long brandId,
            String brand,
            long categoryId,
            String categoryName,
            List<String> sellingPoints,
            String description,
            String servicePolicy,
            String status,
            int mysqlVersion,
            long esVersion,
            java.time.LocalDateTime publishedAt,
            java.time.LocalDateTime updatedAt) {
    }

    private record SkuRow(
            long id,
            String code,
            String barcode,
            BigDecimal price,
            BigDecimal marketPrice,
            int weightGrams,
            long stockHint,
            boolean onSale,
            int version) {
    }
}
