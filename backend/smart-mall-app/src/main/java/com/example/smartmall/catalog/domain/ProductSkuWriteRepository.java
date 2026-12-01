// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入精确金额和数值处理。
import java.math.BigDecimal;
// 引入有序列表。
import java.util.List;
// 引入显式表达可能不存在的结果。
import java.util.Optional;

// 定义SKU持久化访问契约，将业务规则与具体 JDBC 实现分离。
public interface ProductSkuWriteRepository {

    // 通过 FOR UPDATE 锁定目标记录，供同一事务内的规则与版本校验使用。
    Optional<SkuRecord> findForUpdate(long productId, long skuId);

    // 读取类目启用的 SKU 属性模板，供规格校验与规范排序。
    List<SkuAttributeDefinition> findSkuAttributeDefinitions(long categoryId);

    // 检查 SKU 编码是否已被其他有效 SKU 使用。
    boolean existsSkuCode(String skuCode, long excludedId);

    // 非空条码才检查唯一性，并排除当前 SKU。
    boolean existsBarcode(String barcode, long excludedId);

    // 检查同商品下是否已有相同规范规格摘要。
    boolean existsSpecHash(long productId, byte[] specHash, long excludedId);

    // 检查历史订单是否引用 SKU，防止删除已成交的规格。
    boolean hasOrderReference(long skuId);

    // 把SKU字段绑定到 INSERT 语句，创建初始版本的数据库记录。
    void insert(
            // 记录标识。
            long id,
            // 商品 ID。
            long productId,
            // SKU 编码。
            String skuCode,
            // SKU 条码。
            String barcode,
            // 规范化的规格 JSON。
            String specJson,
            // 规格 JSON 的 SHA-256 摘要。
            byte[] specHash,
            // 销售价。
            BigDecimal salePrice,
            // 市场参考价。
            BigDecimal marketPrice,
            // SKU 重量（克）。
            int weightGrams,
            // 状态。
            String status,
            // 显示排序值。
            int sortOrder);

    // 写入 SKU 各规格属性的结构化明细。
    void insertSpecs(long skuId, List<SkuSpecValue> specs);

    // 在目标 ID 和期望版本都匹配时更新SKU字段，并用影响行数反馈并发冲突。
    boolean update(
            // 记录标识。
            long id,
            // 商品 ID。
            long productId,
            // SKU 编码。
            String skuCode,
            // SKU 条码。
            String barcode,
            // 规范化的规格 JSON。
            String specJson,
            // 规格 JSON 的 SHA-256 摘要。
            byte[] specHash,
            // 销售价。
            BigDecimal salePrice,
            // 市场参考价。
            BigDecimal marketPrice,
            // SKU 重量（克）。
            int weightGrams,
            // 状态。
            String status,
            // 显示排序值。
            int sortOrder,
            // 调用方持有的记录版本。
            long expectedVersion);

    // 删除 SKU 原有规格明细，完整替换时再插入新明细。
    void deleteSpecs(long skuId);

    // 在 ID 与版本匹配时写入软删除时间并提升SKU版本。
    boolean softDelete(long id, long productId, long expectedVersion);

    // 定义SKU数据库记录。
    record SkuRecord(
            // 记录标识。
            long id,
            // 商品 ID。
            long productId,
            // SKU 编码。
            String skuCode,
            // SKU 条码。
            String barcode,
            // 状态。
            String status,
            // 记录版本。
            long version) {
    }

    // 定义类目 SKU 模板的属性类型、选项、必填及排序定义。
    record SkuAttributeDefinition(
            // 属性 ID。
            long attributeId,
            // 属性值类型。
            String valueType,
            // 属性允许选项的 JSON。
            String optionJson,
            // 该属性是否必填。
            boolean required,
            // 显示排序值。
            int sortOrder) {
    }

    // 定义SKU 单个属性的选项编码、文本及排序值。
    record SkuSpecValue(
            // 属性 ID。
            long attributeId,
            // 选项编码。
            String optionCode,
            // 属性文本值。
            String valueText,
            // 显示排序值。
            int sortOrder) {
    }
}
