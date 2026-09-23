package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.CategoryDefinition;
import com.example.smartmall.catalog.domain.CategoryRepository;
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
}
