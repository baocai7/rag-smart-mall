// 商品目录模块的数据库与缓存实现包。
package com.example.smartmall.catalog.infrastructure;

// 引入启用类目的 ID、父节点与排序定义。
import com.example.smartmall.catalog.domain.CategoryDefinition;
// 引入类目层级、状态与版本记录。
import com.example.smartmall.catalog.domain.CategoryRecord;
// 引入类目持久化访问端口。
import com.example.smartmall.catalog.domain.CategoryRepository;
// 引入类目的标识、父节点、层级、启停、引用数量和版本。
import com.example.smartmall.catalog.domain.ManagedCategory;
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
// 读取并维护类目数据，支持行锁、版本条件更新、软删除和按祖先路径查询后代。
public class JdbcCategoryRepository implements CategoryRepository {

    // 带参数绑定的 JDBC 执行器。
    private final JdbcTemplate jdbcTemplate;

    // 注入类目处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public JdbcCategoryRepository(JdbcTemplate jdbcTemplate) {
        // 保存注入的带参数绑定的 JDBC 执行器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现接口约定的目录操作。
    @Override
    // 读取启用类目定义，用于公开类目树或可索引视图的祖先链校验。
    public List<CategoryDefinition> findEnabled() {
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
        return jdbcTemplate.query("""
                SELECT id, parent_id, category_code, name, level, sort_order
                FROM mall_category
                WHERE status = 'ENABLED' AND deleted_at IS NULL
                ORDER BY sort_order, name, category_code, id
                """, (resultSet, rowNumber) -> {
            // 设置父类目 ID：读取数据库列 parent_id（父类目 ID）。
            long parentId = resultSet.getLong("parent_id");
            // 设置nullableParentId：区分数据库 NULL 与 JDBC 读取基本类型时得到的零值。
            Long nullableParentId = resultSet.wasNull() ? null : parentId;
            // 返回启用类目的标识、父节点、编码、名称、层级与排序。
            return new CategoryDefinition(
                    resultSet.getLong("id"),
                    // 传入nullableParentId。
                    nullableParentId,
                    resultSet.getString("category_code"),
                    resultSet.getString("name"),
                    resultSet.getInt("level"),
                    resultSet.getInt("sort_order"));
        });
    }

    // 实现接口约定的目录操作。
    @Override
    // 读取管理端需要的完整目录记录，保留启停与版本等管理信息。
    public List<ManagedCategory> findAllManaged() {
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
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
            // 设置父类目 ID：读取数据库列 parent_id（父类目 ID）。
            long parentId = resultSet.getLong("parent_id");
            // 设置nullableParentId：区分数据库 NULL 与 JDBC 读取基本类型时得到的零值。
            Long nullableParentId = resultSet.wasNull() ? null : parentId;
            // 返回类目的标识、父节点、层级、启停、引用数量和版本。
            return new ManagedCategory(
                    resultSet.getLong("id"),
                    // 传入nullableParentId。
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

    // 实现接口约定的目录操作。
    @Override
    // 通过 FOR UPDATE 锁定目标记录，供同一事务内的规则与版本校验使用。
    public Optional<CategoryRecord> findForUpdate(long id) {
        // 设置数据库查询得到的行：执行参数化 SQL，并把结果行映射为目录数据。
        List<CategoryRecord> rows = jdbcTemplate.query("""
                SELECT id, parent_id, category_code, name, level, path,
                       sort_order, status, version
                FROM mall_category
                WHERE id = ? AND deleted_at IS NULL
                FOR UPDATE
                """, (resultSet, rowNumber) -> toRecord(resultSet), id);
        // 返回空结果或包含首条数据库记录的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现接口约定的目录操作。
    @Override
    // 按 ID 回查未删除的目录记录。
    public Optional<ManagedCategory> findManagedById(long id) {
        // 设置数据库查询得到的行：执行参数化 SQL，并把结果行映射为目录数据。
        List<ManagedCategory> rows = jdbcTemplate.query("""
                SELECT c.id, c.parent_id, c.category_code, c.name, c.level,
                       c.sort_order, c.status, c.version,
                       (SELECT COUNT(*) FROM mall_product p
                        WHERE p.category_id = c.id AND p.deleted_at IS NULL) AS product_count
                FROM mall_category c
                WHERE c.id = ? AND c.deleted_at IS NULL
                """, (resultSet, rowNumber) -> {
            // 设置父类目 ID：读取数据库列 parent_id（父类目 ID）。
            long parentId = resultSet.getLong("parent_id");
            // 设置nullableParentId：区分数据库 NULL 与 JDBC 读取基本类型时得到的零值。
            Long nullableParentId = resultSet.wasNull() ? null : parentId;
            // 返回类目的标识、父节点、层级、启停、引用数量和版本。
            return new ManagedCategory(
                    resultSet.getLong("id"),
                    // 传入nullableParentId。
                    nullableParentId,
                    resultSet.getString("category_code"),
                    resultSet.getString("name"),
                    resultSet.getInt("level"),
                    resultSet.getInt("sort_order"),
                    "ENABLED".equals(resultSet.getString("status")),
                    resultSet.getLong("product_count"),
                    resultSet.getInt("version"));
        }, id);
        // 返回空结果或包含首条数据库记录的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现接口约定的目录操作。
    @Override
    // 检查业务编码是否与其他有效记录重复。
    public boolean existsCode(String code, long excludedId) {
        // 设置数据库计数结果：执行参数化单值查询，读取数量或存在性结果。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_category
                WHERE category_code = ? AND id <> ?
                """, Integer.class, code, excludedId);
        // 返回数据库计数是否非空且大于零，即对应记录是否存在。
        return count != null && count > 0;
    }

    // 实现接口约定的目录操作。
    @Override
    // 把类目字段绑定到 INSERT 语句，创建初始版本的数据库记录。
    public void insert(long id, Long parentId, String code, String name,
            // 类目层级。
            int level, String path, int sortOrder) {
        // 按目标标识与版本更新类目数据库记录。
        jdbcTemplate.update("""
                INSERT INTO mall_category
                    (id, parent_id, category_code, name, level, path, sort_order, status, version)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'DISABLED', 0)
                """, id, parentId, code, name, level, path, sortOrder);
    }

    // 实现接口约定的目录操作。
    @Override
    // 在目标 ID 和期望版本都匹配时更新类目字段，并用影响行数反馈并发冲突。
    public boolean update(long id, Long parentId, String name, int level, String path,
            // 显示排序值。
            int sortOrder, long expectedVersion) {
        // 返回执行参数化写入，并用影响行数判断是否成功。
        return jdbcTemplate.update("""
                UPDATE mall_category
                SET parent_id = ?, name = ?, level = ?, path = ?, sort_order = ?, version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                """, parentId, name, level, path, sortOrder, id, expectedVersion) == 1;
    }

    // 实现接口约定的目录操作。
    @Override
    // 用 ID 与期望版本条件更新类目状态，并增加记录版本。
    public boolean updateStatus(long id, String status, long expectedVersion) {
        // 返回执行参数化写入，并用影响行数判断是否成功。
        return jdbcTemplate.update("""
                UPDATE mall_category
                SET status = ?, version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                """, status, id, expectedVersion) == 1;
    }

    // 实现接口约定的目录操作。
    @Override
    // 在 ID 与版本匹配时写入软删除时间并提升类目版本。
    public boolean softDelete(long id, long expectedVersion) {
        // 返回执行参数化写入，并用影响行数判断是否成功。
        return jdbcTemplate.update("""
                UPDATE mall_category
                SET deleted_at = CURRENT_TIMESTAMP(3), status = 'DISABLED', version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                """, id, expectedVersion) == 1;
    }

    // 实现接口约定的目录操作。
    @Override
    // 检查是否仍有未删除的直接子类目，阻止删除父类目。
    public boolean hasActiveChild(long parentId) {
        // 设置数据库计数结果：执行参数化单值查询，读取数量或存在性结果。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_category
                WHERE parent_id = ? AND deleted_at IS NULL
                """, Integer.class, parentId);
        // 返回数据库计数是否非空且大于零，即对应记录是否存在。
        return count != null && count > 0;
    }

    // 实现接口约定的目录操作。
    @Override
    // 检查是否仍有未删除的商品引用此类目。
    public boolean hasActiveProduct(long categoryId) {
        // 设置数据库计数结果：执行参数化单值查询，读取数量或存在性结果。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_product
                WHERE category_id = ? AND deleted_at IS NULL
                """, Integer.class, categoryId);
        // 返回数据库计数是否非空且大于零，即对应记录是否存在。
        return count != null && count > 0;
    }

    // 实现接口约定的目录操作。
    @Override
    // 按祖先路径前缀读取并锁定后代类目，支持整棵子树移动。
    public List<CategoryRecord> findSubtreeForUpdate(String pathPrefix) {
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
        return jdbcTemplate.query("""
                SELECT id, parent_id, category_code, name, level, path,
                       sort_order, status, version
                FROM mall_category
                WHERE deleted_at IS NULL AND path LIKE ?
                ORDER BY level, id
                FOR UPDATE
                """, (resultSet, rowNumber) -> toRecord(resultSet), pathPrefix + "%");
    }

    // 实现接口约定的目录操作。
    @Override
    // 写入后代类目的新层级和祖先路径，并提升版本。
    public void updateHierarchy(long id, int level, String path) {
        // 按目标标识与版本更新类目数据库记录。
        jdbcTemplate.update("""
                UPDATE mall_category
                SET level = ?, path = ?, version = version + 1
                WHERE id = ? AND deleted_at IS NULL
                """, level, path, id);
    }

    // 从数据库行读取类目层级、状态和版本信息。
    private CategoryRecord toRecord(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        // 设置父类目 ID：读取数据库列 parent_id（父类目 ID）。
        long parentId = resultSet.getLong("parent_id");
        // 设置nullableParentId：区分数据库 NULL 与 JDBC 读取基本类型时得到的零值。
        Long nullableParentId = resultSet.wasNull() ? null : parentId;
        // 返回类目数据库记录。
        return new CategoryRecord(
                resultSet.getLong("id"),
                // 传入nullableParentId。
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
