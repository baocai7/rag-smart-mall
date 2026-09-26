package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.CategoryAttributeRepository;
import com.example.smartmall.catalog.domain.ManagedCategoryAttribute;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcCategoryAttributeRepository implements CategoryAttributeRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcCategoryAttributeRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean existsActiveCategory(long categoryId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_category
                WHERE id = ? AND deleted_at IS NULL
                """, Integer.class, categoryId);
        return count != null && count > 0;
    }

    @Override
    public boolean existsAttribute(long attributeId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_attribute WHERE id = ?
                """, Integer.class, attributeId);
        return count != null && count > 0;
    }

    @Override
    public boolean existsBinding(long categoryId, long attributeId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_category_attribute
                WHERE category_id = ? AND attribute_id = ?
                """, Integer.class, categoryId, attributeId);
        return count != null && count > 0;
    }

    @Override
    public List<ManagedCategoryAttribute> findManagedByCategory(long categoryId) {
        return jdbcTemplate.query("""
                SELECT a.id, a.attribute_code, a.name, a.value_type, a.unit,
                       a.option_json, ca.required_flag, ca.sku_flag, ca.sort_order
                FROM mall_category_attribute ca
                JOIN mall_attribute a ON a.id = ca.attribute_id
                WHERE ca.category_id = ?
                ORDER BY ca.sort_order, a.attribute_code, a.id
                """, (resultSet, rowNumber) -> toManaged(resultSet), categoryId);
    }

    @Override
    public Optional<ManagedCategoryAttribute> findManagedByCategoryAndAttribute(
            long categoryId, long attributeId) {
        List<ManagedCategoryAttribute> rows = jdbcTemplate.query("""
                SELECT a.id, a.attribute_code, a.name, a.value_type, a.unit,
                       a.option_json, ca.required_flag, ca.sku_flag, ca.sort_order
                FROM mall_category_attribute ca
                JOIN mall_attribute a ON a.id = ca.attribute_id
                WHERE ca.category_id = ? AND ca.attribute_id = ?
                """, (resultSet, rowNumber) -> toManaged(resultSet), categoryId, attributeId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public void insertBinding(long categoryId, long attributeId,
            boolean required, boolean sku, int sortOrder) {
        jdbcTemplate.update("""
                INSERT INTO mall_category_attribute
                  (category_id, attribute_id, required_flag, sku_flag, sort_order)
                VALUES (?, ?, ?, ?, ?)
                """, categoryId, attributeId, required, sku, sortOrder);
    }

    private ManagedCategoryAttribute toManaged(java.sql.ResultSet resultSet)
            throws java.sql.SQLException {
        return new ManagedCategoryAttribute(
                resultSet.getLong("id"),
                resultSet.getString("attribute_code"),
                resultSet.getString("name"),
                resultSet.getString("value_type"),
                resultSet.getString("unit"),
                resultSet.getString("option_json"),
                resultSet.getBoolean("required_flag"),
                resultSet.getBoolean("sku_flag"),
                resultSet.getInt("sort_order"));
    }
}
