package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.BrandRepository;
import com.example.smartmall.catalog.domain.BrandRecord;
import com.example.smartmall.catalog.domain.ManagedBrand;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcBrandRepository implements BrandRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcBrandRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<String> findPublicNames() {
        return jdbcTemplate.queryForList("""
                SELECT b.name
                FROM mall_brand b
                WHERE b.status = 'ENABLED'
                  AND b.deleted_at IS NULL
                  AND EXISTS (
                    SELECT 1
                    FROM mall_product p
                    WHERE p.brand_id = b.id
                      AND p.status = 'ON_SALE'
                      AND p.deleted_at IS NULL
                  )
                ORDER BY b.sort_order, b.name, b.brand_code, b.id
                """, String.class);
    }

    @Override
    public List<ManagedBrand> findAllManaged() {
        return jdbcTemplate.query("""
                SELECT b.id,
                       b.brand_code,
                       b.name,
                       b.logo_file_id,
                       b.description,
                       b.sort_order,
                       b.status,
                       b.version,
                       (SELECT COUNT(*)
                        FROM mall_product p
                        WHERE p.brand_id = b.id AND p.deleted_at IS NULL) AS product_count
                FROM mall_brand b
                WHERE b.deleted_at IS NULL
                ORDER BY b.sort_order, b.name, b.brand_code, b.id
                """, (resultSet, rowNumber) -> toManagedBrand(resultSet));
    }

    @Override
    public Optional<BrandRecord> findForUpdate(long id) {
        List<BrandRecord> rows = jdbcTemplate.query("""
                SELECT id, brand_code, name, description, sort_order, status, version
                FROM mall_brand
                WHERE id = ? AND deleted_at IS NULL
                FOR UPDATE
                """, (resultSet, rowNumber) -> new BrandRecord(
                resultSet.getLong("id"),
                resultSet.getString("brand_code"),
                resultSet.getString("name"),
                resultSet.getString("description"),
                resultSet.getInt("sort_order"),
                resultSet.getString("status"),
                resultSet.getInt("version")), id);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public Optional<ManagedBrand> findManagedById(long id) {
        List<ManagedBrand> rows = jdbcTemplate.query("""
                SELECT b.id,
                       b.brand_code,
                       b.name,
                       b.logo_file_id,
                       b.description,
                       b.sort_order,
                       b.status,
                       b.version,
                       (SELECT COUNT(*)
                        FROM mall_product p
                        WHERE p.brand_id = b.id AND p.deleted_at IS NULL) AS product_count
                FROM mall_brand b
                WHERE b.id = ? AND b.deleted_at IS NULL
                """, (resultSet, rowNumber) -> toManagedBrand(resultSet), id);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public boolean existsCode(String code, long excludedId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_brand
                WHERE brand_code = ? AND id <> ?
                """, Integer.class, code, excludedId);
        return count != null && count > 0;
    }

    @Override
    public void insert(long id, String code, String name, String description, int sortOrder) {
        jdbcTemplate.update("""
                INSERT INTO mall_brand
                    (id, brand_code, name, description, sort_order, status, version)
                VALUES (?, ?, ?, ?, ?, 'DISABLED', 0)
                """, id, code, name, description, sortOrder);
    }

    @Override
    public boolean update(long id, String name, String description, int sortOrder,
            long expectedVersion) {
        return jdbcTemplate.update("""
                UPDATE mall_brand
                SET name = ?, description = ?, sort_order = ?, version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                """, name, description, sortOrder, id, expectedVersion) == 1;
    }

    @Override
    public boolean updateStatus(long id, String status, long expectedVersion) {
        return jdbcTemplate.update("""
                UPDATE mall_brand
                SET status = ?, version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                """, status, id, expectedVersion) == 1;
    }

    @Override
    public boolean softDelete(long id, long expectedVersion) {
        return jdbcTemplate.update("""
                UPDATE mall_brand
                SET deleted_at = CURRENT_TIMESTAMP(3), status = 'DISABLED', version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                """, id, expectedVersion) == 1;
    }

    @Override
    public boolean hasOnSaleProduct(long brandId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_product
                WHERE brand_id = ? AND status = 'ON_SALE' AND deleted_at IS NULL
                """, Integer.class, brandId);
        return count != null && count > 0;
    }

    @Override
    public boolean hasProductReference(long brandId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_product
                WHERE brand_id = ? AND deleted_at IS NULL
                """, Integer.class, brandId);
        return count != null && count > 0;
    }

    private ManagedBrand toManagedBrand(java.sql.ResultSet resultSet)
            throws java.sql.SQLException {
            long logoFileId = resultSet.getLong("logo_file_id");
            Long nullableLogoFileId = resultSet.wasNull() ? null : logoFileId;
            return new ManagedBrand(
                    resultSet.getLong("id"),
                    resultSet.getString("brand_code"),
                    resultSet.getString("name"),
                    nullableLogoFileId,
                    resultSet.getString("description"),
                    resultSet.getInt("sort_order"),
                    "ENABLED".equals(resultSet.getString("status")),
                    resultSet.getLong("product_count"),
                    resultSet.getInt("version"));
    }
}
