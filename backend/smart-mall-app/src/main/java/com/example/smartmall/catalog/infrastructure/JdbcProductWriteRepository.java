// 商品目录模块的数据库与缓存实现包。
package com.example.smartmall.catalog.infrastructure;

// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductWriteRepository;
// 引入商品数据库记录。
import com.example.smartmall.catalog.domain.ProductWriteRepository.ProductRecord;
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
// 通过 JDBC 写入商品主体，在行锁与版本条件下更新记录，并校验商品编号和目录引用。
public class JdbcProductWriteRepository implements ProductWriteRepository {

    // 带参数绑定的 JDBC 执行器。
    private final JdbcTemplate jdbcTemplate;

    // 注入商品处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public JdbcProductWriteRepository(JdbcTemplate jdbcTemplate) {
        // 保存注入的带参数绑定的 JDBC 执行器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现接口约定的目录操作。
    @Override
    // 通过 FOR UPDATE 锁定目标记录，供同一事务内的规则与版本校验使用。
    public Optional<ProductRecord> findForUpdate(long id) {
        // 设置数据库查询得到的行：执行参数化 SQL，并把结果行映射为目录数据。
        List<ProductRecord> rows = jdbcTemplate.query("""
                SELECT id, product_no, category_id, brand_id, title, subtitle,
                       selling_points, detail_html, service_policy, status, version
                FROM mall_product
                WHERE id = ? AND deleted_at IS NULL
                FOR UPDATE
                """, (resultSet, rowNumber) -> {
            // 用包装类型读取可空品牌 ID，保留无品牌与数字 ID 的区别。
            Long brandId = resultSet.getObject("brand_id", Long.class);
            // 返回商品数据库记录。
            return new ProductRecord(
                    resultSet.getLong("id"),
                    resultSet.getString("product_no"),
                    resultSet.getLong("category_id"),
                    // 传入品牌 ID。
                    brandId,
                    resultSet.getString("title"),
                    resultSet.getString("subtitle"),
                    resultSet.getString("selling_points"),
                    resultSet.getString("detail_html"),
                    resultSet.getString("service_policy"),
                    resultSet.getString("status"),
                    resultSet.getLong("version"));
        }, id);
        // 返回空结果或包含首条数据库记录的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现接口约定的目录操作。
    @Override
    // 检查商品编号唯一性，并排除本次正在操作的 ID。
    public boolean existsProductNo(String productNo, long excludedId) {
        // 设置数据库计数结果：执行参数化单值查询，读取数量或存在性结果。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_product
                WHERE product_no = ? AND id <> ?
                """, Integer.class, productNo, excludedId);
        // 返回数据库计数是否非空且大于零，即对应记录是否存在。
        return count != null && count > 0;
    }

    // 实现接口约定的目录操作。
    @Override
    // 检查引用的类目尚未删除。
    public boolean categoryExists(long categoryId) {
        // 设置数据库计数结果：执行参数化单值查询，读取数量或存在性结果。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_category
                WHERE id = ? AND deleted_at IS NULL
                """, Integer.class, categoryId);
        // 返回数据库计数是否非空且大于零，即对应记录是否存在。
        return count != null && count > 0;
    }

    // 实现接口约定的目录操作。
    @Override
    // 检查引用的品牌尚未删除。
    public boolean brandExists(long brandId) {
        // 设置数据库计数结果：执行参数化单值查询，读取数量或存在性结果。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_brand
                WHERE id = ? AND deleted_at IS NULL
                """, Integer.class, brandId);
        // 返回数据库计数是否非空且大于零，即对应记录是否存在。
        return count != null && count > 0;
    }

    // 实现接口约定的目录操作。
    @Override
    // 把商品字段绑定到 INSERT 语句，创建初始版本的数据库记录。
    public void insert(long id, String productNo, long categoryId, Long brandId, String title,
            // 商品副标题。
            String subtitle, String sellingPoints, String detailHtml, String servicePolicy,
            // 命令中的操作者 ID。
            long actorUserId) {
        // 按目标标识与版本更新商品数据库记录。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                    (id, product_no, category_id, brand_id, title, subtitle, selling_points,
                     detail_html, service_policy, status, version, created_by, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', 0, ?, ?)
                """, id, productNo, categoryId, brandId, title, subtitle, sellingPoints,
                detailHtml, servicePolicy, actorUserId, actorUserId);
    }

    // 实现接口约定的目录操作。
    @Override
    // 在目标 ID 和期望版本都匹配时更新商品字段，并用影响行数反馈并发冲突。
    public boolean update(long id, long categoryId, Long brandId, String title, String subtitle,
            // 商品卖点。
            String sellingPoints, String detailHtml, String servicePolicy, long expectedVersion,
            // 命令中的操作者 ID。
            long actorUserId) {
        // 返回执行参数化写入，并用影响行数判断是否成功。
        return jdbcTemplate.update("""
                UPDATE mall_product
                SET category_id = ?, brand_id = ?, title = ?, subtitle = ?, selling_points = ?,
                    detail_html = ?, service_policy = ?, updated_by = ?, version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                """, categoryId, brandId, title, subtitle, sellingPoints, detailHtml,
                // 绑定剩余字段、目标 ID 和期望版本；只有恰好修改一行才表示写入成功。
                servicePolicy, actorUserId, id, expectedVersion) == 1;
    }

    // 实现接口约定的目录操作。
    @Override
    // 处理商品的 bumpVersion 操作。
    public boolean bumpVersion(long id, long expectedVersion, long actorUserId) {
        // 返回执行参数化写入，并用影响行数判断是否成功。
        return jdbcTemplate.update("""
                UPDATE mall_product
                SET updated_by = ?, version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                """, actorUserId, id, expectedVersion) == 1;
    }
}
