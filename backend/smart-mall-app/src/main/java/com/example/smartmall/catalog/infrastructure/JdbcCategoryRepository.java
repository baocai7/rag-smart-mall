package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.CategoryDefinition;
import com.example.smartmall.catalog.domain.CategoryRecord;
import com.example.smartmall.catalog.domain.CategoryRepository;
import com.example.smartmall.catalog.domain.ManagedCategory;
import java.util.List;
import java.util.Optional;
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

    @Override
    public Optional<CategoryRecord> findForUpdate(long id) {
        List<CategoryRecord> rows = jdbcTemplate.query("""
                SELECT id, parent_id, category_code, name, level, path,
                       sort_order, status, version
                FROM mall_category
                WHERE id = ? AND deleted_at IS NULL
                FOR UPDATE
                """, (resultSet, rowNumber) -> toRecord(resultSet), id);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public Optional<ManagedCategory> findManagedById(long id) {
        List<ManagedCategory> rows = jdbcTemplate.query("""
                SELECT c.id, c.parent_id, c.category_code, c.name, c.level,
                       c.sort_order, c.status, c.version,
                       (SELECT COUNT(*) FROM mall_product p
                        WHERE p.category_id = c.id AND p.deleted_at IS NULL) AS product_count
                FROM mall_category c
                WHERE c.id = ? AND c.deleted_at IS NULL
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
        }, id);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public boolean existsCode(String code, long excludedId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_category
                WHERE category_code = ? AND id <> ?
                """, Integer.class, code, excludedId);
        return count != null && count > 0;
    }

    @Override
    public void insert(long id, Long parentId, String code, String name,
            int level, String path, int sortOrder) {
        jdbcTemplate.update("""
                INSERT INTO mall_category
                    (id, parent_id, category_code, name, level, path, sort_order, status, version)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'DISABLED', 0)
                """, id, parentId, code, name, level, path, sortOrder);
    }

    @Override
    public boolean update(long id, Long parentId, String name, int level, String path,
            int sortOrder, long expectedVersion) {
        return jdbcTemplate.update("""
                UPDATE mall_category
                SET parent_id = ?, name = ?, level = ?, path = ?, sort_order = ?, version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                """, parentId, name, level, path, sortOrder, id, expectedVersion) == 1;
    }

    @Override
    public boolean updateStatus(long id, String status, long expectedVersion) {
        return jdbcTemplate.update("""
                UPDATE mall_category
                SET status = ?, version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                """, status, id, expectedVersion) == 1;
    }

    @Override
    public boolean softDelete(long id, long expectedVersion) {
        return jdbcTemplate.update("""
                UPDATE mall_category
                SET deleted_at = CURRENT_TIMESTAMP(3), status = 'DISABLED', version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                """, id, expectedVersion) == 1;
    }

    @Override
    public boolean hasActiveChild(long parentId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_category
                WHERE parent_id = ? AND deleted_at IS NULL
                """, Integer.class, parentId);
        return count != null && count > 0;
    }

    @Override
    public boolean hasActiveProduct(long categoryId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_product
                WHERE category_id = ? AND deleted_at IS NULL
                """, Integer.class, categoryId);
        return count != null && count > 0;
    }

    @Override
    public List<CategoryRecord> findSubtreeForUpdate(String pathPrefix) {
        return jdbcTemplate.query("""
                SELECT id, parent_id, category_code, name, level, path,
                       sort_order, status, version
                FROM mall_category
                WHERE deleted_at IS NULL AND path LIKE ?
                ORDER BY level, id
                FOR UPDATE
                """, (resultSet, rowNumber) -> toRecord(resultSet), pathPrefix + "%");
    }

    @Override
    public void updateHierarchy(long id, int level, String path) {
        jdbcTemplate.update("""
                UPDATE mall_category
                SET level = ?, path = ?, version = version + 1
                WHERE id = ? AND deleted_at IS NULL
                """, level, path, id);
    }

    private CategoryRecord toRecord(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        long parentId = resultSet.getLong("parent_id");
        Long nullableParentId = resultSet.wasNull() ? null : parentId;
        return new CategoryRecord(
                resultSet.getLong("id"),
                nullableParentId,
                resultSet.getString("category_code"),
                resultSet.getString("name"),
                resultSet.getInt("level"),
                resultSet.getString("path"),
                resultSet.getInt("sort_order"),
                resultSet.getString("status"),
                resultSet.getInt("version"));
    }
}
