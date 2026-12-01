// 商品目录模块的数据库与缓存实现包。
package com.example.smartmall.catalog.infrastructure;

// 引入目录数据持久化访问端口。
import com.example.smartmall.catalog.domain.GuideCatalogRepository;
// 引入有序列表。
import java.util.List;
// 引入参数化 JDBC 查询和写入。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入Spring 仓储组件注册注解。
import org.springframework.stereotype.Repository;

// 注册为 Spring 仓储组件，承接目录持久化访问。
@Repository
// 为导购语义映射读取当前启用的叶子类目、类目 SKU 属性与品牌，保留多结果以便上层拒绝歧义。
public class JdbcGuideCatalogRepository implements GuideCatalogRepository {
    // 带参数绑定的 JDBC 执行器。
    private final JdbcTemplate jdbc;
    // 注入目录数据处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public JdbcGuideCatalogRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    // 按名称精确查找祖先链均启用、层级有效的叶子类目 ID，保留多结果以发现歧义。
    @Override public List<Long> findLeafCategoryIds(String label) {
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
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

    // 按类目与名称或编码读取启用的 SKU 属性定义。
    @Override public List<Attribute> findSkuAttributes(long categoryId, String label) {
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
        return jdbc.query("""
                SELECT a.attribute_code, a.value_type, a.option_json FROM mall_category_attribute ca
                JOIN mall_attribute a ON a.id = ca.attribute_id
                WHERE ca.category_id = ? AND ca.sku_flag = 1 AND a.status = 'ENABLED'
                  AND (BINARY a.name = BINARY ? OR BINARY a.attribute_code = BINARY ?)
                ORDER BY a.id LIMIT 2
                """, (rs, n) -> new Attribute(rs.getString("attribute_code"),
                rs.getString("value_type"), rs.getString("option_json")), categoryId, label, label);
    }

    // 按名称精确读取启用且未删除品牌的正式名称，保留多结果以发现歧义。
    @Override public List<String> findBrandNames(String label) {
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
        return jdbc.query("""
                SELECT name FROM mall_brand WHERE status = 'ENABLED' AND deleted_at IS NULL
                  AND BINARY name = BINARY ? ORDER BY id LIMIT 2
                """, (rs, n) -> rs.getString("name"), label);
    }

    // 按 ID 读取当前启用类目名称，供导购确认时反向校验。
    @Override public List<String> findCategoryNames(long id) {
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
        return jdbc.query("SELECT name FROM mall_category WHERE id = ? AND status = 'ENABLED' AND deleted_at IS NULL",
                (rs, n) -> rs.getString("name"), id);
    }

    // 按正式品牌名称读取启用品牌 ID，检测同名歧义或实体替换。
    @Override public List<Long> findBrandIds(String label) {
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
        return jdbc.query("""
                SELECT id FROM mall_brand WHERE status = 'ENABLED' AND deleted_at IS NULL
                  AND BINARY name = BINARY ? ORDER BY id LIMIT 2
                """, (rs, n) -> rs.getLong("id"), label);
    }
}
