package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.ProductWriteRepository;
import com.example.smartmall.catalog.domain.ProductWriteRepository.ProductRecord;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcProductWriteRepository implements ProductWriteRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcProductWriteRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<ProductRecord> findForUpdate(long id) {
        List<ProductRecord> rows = jdbcTemplate.query("""
                SELECT id, product_no, category_id, brand_id, title, subtitle,
                       selling_points, detail_html, service_policy, status, version
                FROM mall_product
                WHERE id = ? AND deleted_at IS NULL
                FOR UPDATE
                """, (resultSet, rowNumber) -> {
            long brandId = resultSet.getLong("brand_id");
            return new ProductRecord(
                    resultSet.getLong("id"),
                    resultSet.getString("product_no"),
                    resultSet.getLong("category_id"),
                    resultSet.wasNull() ? null : brandId,
                    resultSet.getString("title"),
                    resultSet.getString("subtitle"),
                    resultSet.getString("selling_points"),
                    resultSet.getString("detail_html"),
                    resultSet.getString("service_policy"),
                    resultSet.getString("status"),
                    resultSet.getLong("version"));
        }, id);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public boolean existsProductNo(String productNo, long excludedId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_product
                WHERE product_no = ? AND id <> ?
                """, Integer.class, productNo, excludedId);
        return count != null && count > 0;
    }

    @Override
    public boolean categoryExists(long categoryId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_category
                WHERE id = ? AND deleted_at IS NULL
                """, Integer.class, categoryId);
        return count != null && count > 0;
    }

    @Override
    public boolean brandExists(long brandId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_brand
                WHERE id = ? AND deleted_at IS NULL
                """, Integer.class, brandId);
        return count != null && count > 0;
    }

    @Override
    public void insert(long id, String productNo, long categoryId, Long brandId, String title,
            String subtitle, String sellingPoints, String detailHtml, String servicePolicy,
            long actorUserId) {
        jdbcTemplate.update("""
                INSERT INTO mall_product
                    (id, product_no, category_id, brand_id, title, subtitle, selling_points,
                     detail_html, service_policy, status, version, created_by, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', 0, ?, ?)
                """, id, productNo, categoryId, brandId, title, subtitle, sellingPoints,
                detailHtml, servicePolicy, actorUserId, actorUserId);
    }

    @Override
    public boolean update(long id, long categoryId, Long brandId, String title, String subtitle,
            String sellingPoints, String detailHtml, String servicePolicy, long expectedVersion,
            long actorUserId) {
        return jdbcTemplate.update("""
                UPDATE mall_product
                SET category_id = ?, brand_id = ?, title = ?, subtitle = ?, selling_points = ?,
                    detail_html = ?, service_policy = ?, updated_by = ?, version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                """, categoryId, brandId, title, subtitle, sellingPoints, detailHtml,
                servicePolicy, actorUserId, id, expectedVersion) == 1;
    }

    @Override
    public boolean bumpVersion(long id, long expectedVersion, long actorUserId) {
        return jdbcTemplate.update("""
                UPDATE mall_product
                SET updated_by = ?, version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                """, actorUserId, id, expectedVersion) == 1;
    }
}
