// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入精确金额和数值处理。
import java.math.BigDecimal;
// 引入数据库使用的日期时间值。
import java.time.LocalDateTime;

// 保存商品相关的不可变字段，作为目录业务各层之间传递的数据载体。
public record ManagedProductSummary(
        // 记录标识。
        long id,
        // 商品编号。
        String productNo,
        // 商品标题。
        String title,
        // 品牌名称或记录。
        String brand,
        // 封面文件 ID。
        Long coverFileId,
        // 类目 ID。
        long categoryId,
        // 类目名称。
        String categoryName,
        // SKU 数量。
        long skuCount,
        // 状态。
        String status,
        // MySQL 中的商品版本。
        int mysqlVersion,
        // 已确认应用到搜索索引的版本。
        long esVersion,
        // 最近更新时间。
        LocalDateTime updatedAt,
        // 商品或 SKU 的价格。
        BigDecimal price) {
}
