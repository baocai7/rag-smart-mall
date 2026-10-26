package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.GuideCatalogRepository;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcGuideCatalogRepository implements GuideCatalogRepository {
    private final JdbcTemplate jdbc;
    public JdbcGuideCatalogRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override public List<Long> findLeafCategoryIds(String label) {
        return jdbc.query("""
                WITH RECURSIVE visible AS (
                    SELECT id, name, 1 AS depth FROM mall_category
                    WHERE parent_id IS NULL AND level = 1 AND status = 'ENABLED' AND deleted_at IS NULL
                    UNION ALL
                    SELECT c.id, c.name, v.depth + 1 FROM mall_category c
                    JOIN visible v ON c.parent_id = v.id
                    WHERE v.depth < 5 AND c.level = v.depth + 1
                      AND c.status = 'ENABLED' AND c.deleted_at IS NULL
                )
                SELECT v.id FROM visible v WHERE BINARY v.name = BINARY ?
                  AND NOT EXISTS (SELECT 1 FROM mall_category child
                                  WHERE child.parent_id = v.id AND child.deleted_at IS NULL)
                ORDER BY v.id LIMIT 2
                """, (rs, n) -> rs.getLong("id"), label);
    }

    @Override public List<Attribute> findSkuAttributes(long categoryId, String label) {
        return jdbc.query("""
                SELECT a.attribute_code, a.value_type, a.option_json FROM mall_category_attribute ca
                JOIN mall_attribute a ON a.id = ca.attribute_id
                WHERE ca.category_id = ? AND ca.sku_flag = 1 AND a.status = 'ENABLED'
                  AND (BINARY a.name = BINARY ? OR BINARY a.attribute_code = BINARY ?)
                ORDER BY a.id LIMIT 2
                """, (rs, n) -> new Attribute(rs.getString("attribute_code"),
                rs.getString("value_type"), rs.getString("option_json")), categoryId, label, label);
    }

    @Override public List<String> findBrandNames(String label) {
        return jdbc.query("""
                SELECT name FROM mall_brand WHERE status = 'ENABLED' AND deleted_at IS NULL
                  AND BINARY name = BINARY ? ORDER BY id LIMIT 2
                """, (rs, n) -> rs.getString("name"), label);
    }

    @Override public List<String> findCategoryNames(long id) {
        return jdbc.query("SELECT name FROM mall_category WHERE id = ? AND status = 'ENABLED' AND deleted_at IS NULL",
                (rs, n) -> rs.getString("name"), id);
    }

    @Override public List<Long> findBrandIds(String label) {
        return jdbc.query("""
                SELECT id FROM mall_brand WHERE status = 'ENABLED' AND deleted_at IS NULL
                  AND BINARY name = BINARY ? ORDER BY id LIMIT 2
                """, (rs, n) -> rs.getLong("id"), label);
    }
}
