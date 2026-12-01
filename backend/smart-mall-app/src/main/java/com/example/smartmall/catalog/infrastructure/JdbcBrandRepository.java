// 商品目录模块的数据库与缓存实现包。
package com.example.smartmall.catalog.infrastructure;

// 引入品牌持久化访问端口。
import com.example.smartmall.catalog.domain.BrandRepository;
// 引入品牌的状态与版本记录。
import com.example.smartmall.catalog.domain.BrandRecord;
// 引入品牌的标识、名称、描述、启停、引用数量和版本。
import com.example.smartmall.catalog.domain.ManagedBrand;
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
// 读取并维护品牌数据，支持版本条件更新、启停与软删除，并检查商品引用。
public class JdbcBrandRepository implements BrandRepository {

    // 带参数绑定的 JDBC 执行器。
    private final JdbcTemplate jdbcTemplate;

    // 注入品牌处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public JdbcBrandRepository(JdbcTemplate jdbcTemplate) {
        // 保存注入的带参数绑定的 JDBC 执行器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现接口约定的目录操作。
    @Override
    // 读取启用且未删除品牌的名称，按显示顺序返回。
    public List<String> findPublicNames() {
        // 返回执行参数化查询并读取简单类型列表。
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

    // 实现接口约定的目录操作。
    @Override
    // 读取管理端需要的完整目录记录，保留启停与版本等管理信息。
    public List<ManagedBrand> findAllManaged() {
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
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

    // 实现接口约定的目录操作。
    @Override
    // 通过 FOR UPDATE 锁定目标记录，供同一事务内的规则与版本校验使用。
    public Optional<BrandRecord> findForUpdate(long id) {
        // 设置数据库查询得到的行：执行参数化 SQL，并把结果行映射为目录数据。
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
        // 返回空结果或包含首条数据库记录的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现接口约定的目录操作。
    @Override
    // 按 ID 回查未删除的目录记录。
    public Optional<ManagedBrand> findManagedById(long id) {
        // 设置数据库查询得到的行：执行参数化 SQL，并把结果行映射为目录数据。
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
        // 返回空结果或包含首条数据库记录的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现接口约定的目录操作。
    @Override
    // 检查业务编码是否与其他有效记录重复。
    public boolean existsCode(String code, long excludedId) {
        // 设置数据库计数结果：执行参数化单值查询，读取数量或存在性结果。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_brand
                WHERE brand_code = ? AND id <> ?
                """, Integer.class, code, excludedId);
        // 返回数据库计数是否非空且大于零，即对应记录是否存在。
        return count != null && count > 0;
    }

    // 实现接口约定的目录操作。
    @Override
    // 把品牌字段绑定到 INSERT 语句，创建初始版本的数据库记录。
    public void insert(long id, String code, String name, String description, int sortOrder) {
        // 按目标标识与版本更新品牌数据库记录。
        jdbcTemplate.update("""
                INSERT INTO mall_brand
                    (id, brand_code, name, description, sort_order, status, version)
                VALUES (?, ?, ?, ?, ?, 'DISABLED', 0)
                """, id, code, name, description, sortOrder);
    }

    // 实现接口约定的目录操作。
    @Override
    // 在目标 ID 和期望版本都匹配时更新品牌字段，并用影响行数反馈并发冲突。
    public boolean update(long id, String name, String description, int sortOrder,
            // 调用方持有的记录版本。
            long expectedVersion) {
        // 返回执行参数化写入，并用影响行数判断是否成功。
        return jdbcTemplate.update("""
                UPDATE mall_brand
                SET name = ?, description = ?, sort_order = ?, version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                """, name, description, sortOrder, id, expectedVersion) == 1;
    }

    // 实现接口约定的目录操作。
    @Override
    // 用 ID 与期望版本条件更新品牌状态，并增加记录版本。
    public boolean updateStatus(long id, String status, long expectedVersion) {
        // 返回执行参数化写入，并用影响行数判断是否成功。
        return jdbcTemplate.update("""
                UPDATE mall_brand
                SET status = ?, version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                """, status, id, expectedVersion) == 1;
    }

    // 实现接口约定的目录操作。
    @Override
    // 在 ID 与版本匹配时写入软删除时间并提升品牌版本。
    public boolean softDelete(long id, long expectedVersion) {
        // 返回执行参数化写入，并用影响行数判断是否成功。
        return jdbcTemplate.update("""
                UPDATE mall_brand
                SET deleted_at = CURRENT_TIMESTAMP(3), status = 'DISABLED', version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                """, id, expectedVersion) == 1;
    }

    // 实现接口约定的目录操作。
    @Override
    // 检查品牌下是否仍有上架商品，防止禁用后产生不可用引用。
    public boolean hasOnSaleProduct(long brandId) {
        // 设置数据库计数结果：执行参数化单值查询，读取数量或存在性结果。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_product
                WHERE brand_id = ? AND status = 'ON_SALE' AND deleted_at IS NULL
                """, Integer.class, brandId);
        // 返回数据库计数是否非空且大于零，即对应记录是否存在。
        return count != null && count > 0;
    }

    // 实现接口约定的目录操作。
    @Override
    // 检查是否仍有未删除的商品引用此品牌。
    public boolean hasProductReference(long brandId) {
        // 设置数据库计数结果：执行参数化单值查询，读取数量或存在性结果。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_product
                WHERE brand_id = ? AND deleted_at IS NULL
                """, Integer.class, brandId);
        // 返回数据库计数是否非空且大于零，即对应记录是否存在。
        return count != null && count > 0;
    }

    // 将品牌结果行转换为管理端品牌数据。
    private ManagedBrand toManagedBrand(java.sql.ResultSet resultSet)
            // 结果列读取失败时保留 JDBC 的 SQLException，交由调用链处理。
            throws java.sql.SQLException {
            // 设置品牌标识图片文件 ID：读取数据库列 logo_file_id（品牌标识图片文件 ID）。
            long logoFileId = resultSet.getLong("logo_file_id");
            // 设置nullableLogoFileId：区分数据库 NULL 与 JDBC 读取基本类型时得到的零值。
            Long nullableLogoFileId = resultSet.wasNull() ? null : logoFileId;
            // 返回品牌的标识、名称、描述、启停、引用数量和版本。
            return new ManagedBrand(
                    resultSet.getLong("id"),
                    resultSet.getString("brand_code"),
                    resultSet.getString("name"),
                    // 传入nullableLogoFileId。
                    nullableLogoFileId,
                    resultSet.getString("description"),
                    resultSet.getInt("sort_order"),
                    "ENABLED".equals(resultSet.getString("status")),
                    resultSet.getLong("product_count"),
                    resultSet.getInt("version"));
    }
}
