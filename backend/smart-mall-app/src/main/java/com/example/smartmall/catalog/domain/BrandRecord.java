// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 保存用于编辑与并发校验的品牌名称、描述、状态、排序和版本。
public record BrandRecord(
        // 记录标识。
        long id,
        // 业务编码。
        String code,
        // 显示名称。
        String name,
        // 描述文本。
        String description,
        // 显示排序值。
        int sortOrder,
        // 状态。
        String status,
        // 记录版本。
        int version) {
}
