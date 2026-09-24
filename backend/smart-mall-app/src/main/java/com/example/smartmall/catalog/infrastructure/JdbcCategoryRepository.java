package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.CategoryDefinition;
import com.example.smartmall.catalog.domain.CategoryRepository;
import com.example.smartmall.catalog.domain.ManagedCategory;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcCategoryRepository implements CategoryRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcCategoryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<CategoryDefinition> findEnabled() {
        return jdbcTemplate.query("""
                SELECT id, parent_id, category_code, name, level, sort_order
                FROM mall_category
                WHERE status = 'ENABLED' AND deleted_at IS NULL
                ORDER BY sort_order, name, category_code, id
                """, (resultSet, rowNumber) -> {
            long parentId = resultSet.getLong("parent_id");
            Long nullableParentId = resultSet.wasNull() ? null : parentId;
            return new CategoryDefinition(
                    resultSet.getLong("id"),
                    nullableParentId,
                    resultSet.getString("category_code"),
                    resultSet.getString("name"),
                    resultSet.getInt("level"),
                    resultSet.getInt("sort_order"));
        });
    }

    @Override
    public List<ManagedCategory> findAllManaged() {
        return jdbcTemplate.query("""
                SELECT c.id,
                       c.parent_id,
                       c.category_code,
                       c.name,
                       c.level,
                       c.sort_order,
                       c.status,
                       c.version,
                       (SELECT COUNT(*)
                        FROM mall_product p
                        WHERE p.category_id = c.id AND p.deleted_at IS NULL) AS product_count
                FROM mall_category c
                WHERE c.deleted_at IS NULL
                ORDER BY c.sort_order, c.name, c.category_code, c.id
                """, (resultSet, rowNumber) -> {
            long parentId = resultSet.getLong("parent_id");
            Long nullableParentId = resultSet.wasNull() ? null : parentId;
            return new ManagedCategory(
                    resultSet.getLong("id"),
                    nullableParentId,
                    resultSet.getString("category_code"),
                    resultSet.getString("name"),
                    resultSet.getInt("level"),
                    resultSet.getInt("sort_order"),
                    "ENABLED".equals(resultSet.getString("status")),
                    resultSet.getLong("product_count"),
                    resultSet.getInt("version"));
        });
    }
}
