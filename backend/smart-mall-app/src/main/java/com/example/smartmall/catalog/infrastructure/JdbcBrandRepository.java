package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.BrandRepository;
import com.example.smartmall.catalog.domain.ManagedBrand;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcBrandRepository implements BrandRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcBrandRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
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
                """, (resultSet, rowNumber) -> {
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
        });
    }
}
