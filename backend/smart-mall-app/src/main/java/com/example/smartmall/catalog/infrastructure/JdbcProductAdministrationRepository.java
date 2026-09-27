package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.ManagedProductPage;
import com.example.smartmall.catalog.domain.ManagedProductQuery;
import com.example.smartmall.catalog.domain.ManagedProductSummary;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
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

    public JdbcProductAdministrationRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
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
}
