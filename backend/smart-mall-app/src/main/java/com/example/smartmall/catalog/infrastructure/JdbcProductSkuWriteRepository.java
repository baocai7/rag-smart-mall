// 商品目录模块的数据库与缓存实现包。
package com.example.smartmall.catalog.infrastructure;

// 引入SKU持久化访问端口。
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository;
// 引入类目绑定的 SKU 属性类型、选项及必填定义。
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository.SkuAttributeDefinition;
// 引入SKU数据库记录。
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository.SkuRecord;
// 引入待写入规格明细表的属性和值。
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository.SkuSpecValue;
// 引入精确金额和数值处理。
import java.math.BigDecimal;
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
// 以 JDBC 读写 SKU 和规格明细，检查编码、条码及规格摘要的唯一性，并提供版本条件更新和订单引用检查。
public class JdbcProductSkuWriteRepository implements ProductSkuWriteRepository {

    // 带参数绑定的 JDBC 执行器。
    private final JdbcTemplate jdbcTemplate;

    // 注入SKU处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public JdbcProductSkuWriteRepository(JdbcTemplate jdbcTemplate) {
        // 保存注入的带参数绑定的 JDBC 执行器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现接口约定的目录操作。
    @Override
    // 通过 FOR UPDATE 锁定目标记录，供同一事务内的规则与版本校验使用。
    public Optional<SkuRecord> findForUpdate(long productId, long skuId) {
        // 设置数据库查询得到的行：执行参数化 SQL，并把结果行映射为目录数据。
        List<SkuRecord> rows = jdbcTemplate.query("""
                SELECT id, product_id, sku_code, barcode, status, version
                FROM mall_sku
                WHERE id = ? AND product_id = ? AND deleted_at IS NULL
                FOR UPDATE
                """, (resultSet, rowNumber) -> new SkuRecord(
                resultSet.getLong("id"),
                resultSet.getLong("product_id"),
                resultSet.getString("sku_code"),
                resultSet.getString("barcode"),
                resultSet.getString("status"),
                resultSet.getLong("version")), skuId, productId);
        // 返回空结果或包含首条数据库记录的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现接口约定的目录操作。
    @Override
    // 读取类目启用的 SKU 属性模板，供规格校验与规范排序。
    public List<SkuAttributeDefinition> findSkuAttributeDefinitions(long categoryId) {
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
        return jdbcTemplate.query("""
                SELECT a.id, a.value_type, a.option_json,
                       ca.required_flag, ca.sort_order
                FROM mall_category_attribute ca
                JOIN mall_attribute a ON a.id = ca.attribute_id
                WHERE ca.category_id = ? AND ca.sku_flag = 1
                ORDER BY ca.sort_order, a.attribute_code, a.id
                """, (resultSet, rowNumber) -> new SkuAttributeDefinition(
                resultSet.getLong("id"),
                resultSet.getString("value_type"),
                resultSet.getString("option_json"),
                resultSet.getBoolean("required_flag"),
                resultSet.getInt("sort_order")), categoryId);
    }

    // 实现接口约定的目录操作。
    @Override
    // 检查 SKU 编码是否已被其他有效 SKU 使用。
    public boolean existsSkuCode(String skuCode, long excludedId) {
        // 设置数据库计数结果：执行参数化单值查询，读取数量或存在性结果。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_sku
                WHERE sku_code = ? AND id <> ?
                """, Integer.class, skuCode, excludedId);
        // 返回数据库计数是否非空且大于零，即对应记录是否存在。
        return count != null && count > 0;
    }

    // 实现接口约定的目录操作。
    @Override
    // 非空条码才检查唯一性，并排除当前 SKU。
    public boolean existsBarcode(String barcode, long excludedId) {
        // 没有条码时无需检查条码唯一性。
        if (barcode == null) {
            // 返回校验未通过或本次未执行更新。
            return false;
        }
        // 设置数据库计数结果：执行参数化单值查询，读取数量或存在性结果。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_sku
                WHERE barcode = ? AND id <> ?
                """, Integer.class, barcode, excludedId);
        // 返回数据库计数是否非空且大于零，即对应记录是否存在。
        return count != null && count > 0;
    }

    // 实现接口约定的目录操作。
    @Override
    // 检查同商品下是否已有相同规范规格摘要。
    public boolean existsSpecHash(long productId, byte[] specHash, long excludedId) {
        // 设置数据库计数结果：执行参数化单值查询，读取数量或存在性结果。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_sku
                WHERE product_id = ? AND spec_hash = ? AND id <> ?
                """, Integer.class, productId, specHash, excludedId);
        // 返回数据库计数是否非空且大于零，即对应记录是否存在。
        return count != null && count > 0;
    }

    // 实现接口约定的目录操作。
    @Override
    // 检查历史订单是否引用 SKU，防止删除已成交的规格。
    public boolean hasOrderReference(long skuId) {
        // 设置数据库计数结果：执行参数化单值查询，读取数量或存在性结果。
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order_item WHERE sku_id = ?",
                Integer.class,
                // 传入SKU ID。
                skuId);
        // 返回数据库计数是否非空且大于零，即对应记录是否存在。
        return count != null && count > 0;
    }

    // 实现接口约定的目录操作。
    @Override
    // 把SKU字段绑定到 INSERT 语句，创建初始版本的数据库记录。
    public void insert(long id, long productId, String skuCode, String barcode, String specJson,
            // 规格 JSON 的 SHA-256 摘要。
            byte[] specHash, BigDecimal salePrice, BigDecimal marketPrice, int weightGrams,
            // 状态。
            String status, int sortOrder) {
        // 按目标标识与版本更新SKU数据库记录。
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, barcode, spec_json, spec_hash,
                   sale_price, market_price, weight_grams, status, sort_order, version)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
                """, id, productId, skuCode, barcode, specJson, specHash, salePrice,
                marketPrice, weightGrams, status, sortOrder);
    }

    // 实现接口约定的目录操作。
    @Override
    // 写入 SKU 各规格属性的结构化明细。
    public void insertSpecs(long skuId, List<SkuSpecValue> specs) {
        // 此文本块保存参数化 SQL 的固定结构；外部条件值通过 JDBC 参数绑定。
        jdbcTemplate.batchUpdate("""
                INSERT INTO mall_sku_spec
                  (sku_id, attribute_id, option_code, value_text, sort_order)
                VALUES (?, ?, ?, ?, ?)
                """, specs, specs.size(), (statement, spec) -> {
            statement.setLong(1, skuId);
            statement.setLong(2, spec.attributeId());
            statement.setString(3, spec.optionCode());
            statement.setString(4, spec.valueText());
            statement.setInt(5, spec.sortOrder());
        });
    }

    // 实现接口约定的目录操作。
    @Override
    // 在目标 ID 和期望版本都匹配时更新SKU字段，并用影响行数反馈并发冲突。
    public boolean update(long id, long productId, String skuCode, String barcode, String specJson,
            // 规格 JSON 的 SHA-256 摘要。
            byte[] specHash, BigDecimal salePrice, BigDecimal marketPrice, int weightGrams,
            // 状态。
            String status, int sortOrder, long expectedVersion) {
        // 返回执行参数化写入，并用影响行数判断是否成功。
        return jdbcTemplate.update("""
                UPDATE mall_sku
                SET sku_code = ?, barcode = ?, spec_json = ?, spec_hash = ?,
                    sale_price = ?, market_price = ?, weight_grams = ?, status = ?,
                    sort_order = ?, version = version + 1
                WHERE id = ? AND product_id = ? AND deleted_at IS NULL AND version = ?
                """, skuCode, barcode, specJson, specHash, salePrice, marketPrice,
                // 绑定剩余字段、目标 ID 和期望版本；只有恰好修改一行才表示写入成功。
                weightGrams, status, sortOrder, id, productId, expectedVersion) == 1;
    }

    // 实现接口约定的目录操作。
    @Override
    // 删除 SKU 原有规格明细，完整替换时再插入新明细。
    public void deleteSpecs(long skuId) {
        // 按目标标识与版本更新SKU数据库记录。
        jdbcTemplate.update("DELETE FROM mall_sku_spec WHERE sku_id = ?", skuId);
    }

    // 实现接口约定的目录操作。
    @Override
    // 在 ID 与版本匹配时写入软删除时间并提升SKU版本。
    public boolean softDelete(long id, long productId, long expectedVersion) {
        // 返回执行参数化写入，并用影响行数判断是否成功。
        return jdbcTemplate.update("""
                UPDATE mall_sku
                SET status = 'DISABLED', deleted_at = CURRENT_TIMESTAMP(3),
                    version = version + 1
                WHERE id = ? AND product_id = ? AND deleted_at IS NULL AND version = ?
                """, id, productId, expectedVersion) == 1;
    }
}
