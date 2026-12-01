// 商品目录模块的数据库与缓存实现包。
package com.example.smartmall.catalog.infrastructure;

// 引入类目属性绑定持久化访问端口。
import com.example.smartmall.catalog.domain.CategoryAttributeRepository;
// 引入属性定义与类目绑定标记。
import com.example.smartmall.catalog.domain.ManagedCategoryAttribute;
// 引入有序列表。
import java.util.List;
// 引入显式表达可能不存在的结果。
import java.util.Optional;
// 引入参数化 JDBC 查询和写入。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入Spring 仓储组件注册注解。
import org.springframework.stereotype.Repository;

// 注册为 Spring 仓储组件，承接目录持久化访问。
@Repository
// 检查类目及属性有效性，读取和创建类目属性绑定。
public class JdbcCategoryAttributeRepository implements CategoryAttributeRepository {

    // 带参数绑定的 JDBC 执行器。
    private final JdbcTemplate jdbcTemplate;

    // 注入类目属性绑定处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public JdbcCategoryAttributeRepository(JdbcTemplate jdbcTemplate) {
        // 保存注入的带参数绑定的 JDBC 执行器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现接口约定的目录操作。
    @Override
    // 检查绑定目标类目未删除。
    public boolean existsActiveCategory(long categoryId) {
        // 设置数据库计数结果：执行参数化单值查询，读取数量或存在性结果。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_category
                WHERE id = ? AND deleted_at IS NULL
                """, Integer.class, categoryId);
        // 返回数据库计数是否非空且大于零，即对应记录是否存在。
        return count != null && count > 0;
    }

    // 实现接口约定的目录操作。
    @Override
    // 检查属性定义存在。
    public boolean existsAttribute(long attributeId) {
        // 设置数据库计数结果：执行参数化单值查询，读取数量或存在性结果。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_attribute WHERE id = ?
                """, Integer.class, attributeId);
        // 返回数据库计数是否非空且大于零，即对应记录是否存在。
        return count != null && count > 0;
    }

    // 实现接口约定的目录操作。
    @Override
    // 检查类目与属性是否已经建立绑定。
    public boolean existsBinding(long categoryId, long attributeId) {
        // 设置数据库计数结果：执行参数化单值查询，读取数量或存在性结果。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_category_attribute
                WHERE category_id = ? AND attribute_id = ?
                """, Integer.class, categoryId, attributeId);
        // 返回数据库计数是否非空且大于零，即对应记录是否存在。
        return count != null && count > 0;
    }

    // 实现接口约定的目录操作。
    @Override
    // 读取指定类目的属性绑定与属性定义。
    public List<ManagedCategoryAttribute> findManagedByCategory(long categoryId) {
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
        return jdbcTemplate.query("""
                SELECT a.id, a.attribute_code, a.name, a.value_type, a.unit,
                       a.option_json, ca.required_flag, ca.sku_flag, ca.sort_order
                FROM mall_category_attribute ca
                JOIN mall_attribute a ON a.id = ca.attribute_id
                WHERE ca.category_id = ?
                ORDER BY ca.sort_order, a.attribute_code, a.id
                """, (resultSet, rowNumber) -> toManaged(resultSet), categoryId);
    }

    // 实现接口约定的目录操作。
    @Override
    // 按类目和属性 ID 回查绑定结果。
    public Optional<ManagedCategoryAttribute> findManagedByCategoryAndAttribute(
            // 类目 ID。
            long categoryId, long attributeId) {
        // 设置数据库查询得到的行：执行参数化 SQL，并把结果行映射为目录数据。
        List<ManagedCategoryAttribute> rows = jdbcTemplate.query("""
                SELECT a.id, a.attribute_code, a.name, a.value_type, a.unit,
                       a.option_json, ca.required_flag, ca.sku_flag, ca.sort_order
                FROM mall_category_attribute ca
                JOIN mall_attribute a ON a.id = ca.attribute_id
                WHERE ca.category_id = ? AND ca.attribute_id = ?
                """, (resultSet, rowNumber) -> toManaged(resultSet), categoryId, attributeId);
        // 返回空结果或包含首条数据库记录的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现接口约定的目录操作。
    @Override
    // 创建类目属性绑定，写入必填、SKU 规格及排序标记。
    public void insertBinding(long categoryId, long attributeId,
            // 该属性是否必填。
            boolean required, boolean sku, int sortOrder) {
        // 按目标标识与版本更新类目属性绑定数据库记录。
        jdbcTemplate.update("""
                INSERT INTO mall_category_attribute
                  (category_id, attribute_id, required_flag, sku_flag, sort_order)
                VALUES (?, ?, ?, ?, ?)
                """, categoryId, attributeId, required, sku, sortOrder);
    }

    // 将类目属性绑定结果行转换为管理端数据。
    private ManagedCategoryAttribute toManaged(java.sql.ResultSet resultSet)
            // 结果列读取失败时保留 JDBC 的 SQLException，交由调用链处理。
            throws java.sql.SQLException {
        // 返回属性定义与类目绑定标记。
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
