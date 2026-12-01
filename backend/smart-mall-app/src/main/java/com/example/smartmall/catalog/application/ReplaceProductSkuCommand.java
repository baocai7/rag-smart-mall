// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入有序列表。
import java.util.List;

// 承载SKU操作的应用层输入，供服务执行字段校验、版本检查及持久化。
public record ReplaceProductSkuCommand(
        // SKU 编码。
        String skuCode,
        // SKU 条码。
        String barcode,
        // 规格属性和值。
        List<ProductSkuSpecCommand> specs,
        // 销售价。
        String salePrice,
        // 市场参考价。
        String marketPrice,
        // SKU 重量（克）。
        int weightGrams,
        // 是否启用。
        boolean enabled,
        // 显示排序值。
        int sortOrder,
        // 调用方持有的记录版本。
        long expectedVersion,
        // 调用方持有的商品版本。
        long expectedProductVersion,
        // 命令中的操作者 ID。
        long actorUserId) {
}
