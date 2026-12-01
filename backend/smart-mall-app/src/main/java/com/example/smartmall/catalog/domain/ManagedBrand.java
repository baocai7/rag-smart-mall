// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 保存品牌的标识、名称、描述、启停、引用数量和版本。
public record ManagedBrand(
        // 记录标识。
        long id,
        // 业务编码。
        String code,
        // 显示名称。
        String name,
        // 品牌标识图片文件 ID。
        Long logoFileId,
        // 描述文本。
        String description,
        // 显示排序值。
        int sortOrder,
        // 是否启用。
        boolean enabled,
        // 关联的未删除商品数量。
        long productCount,
        // 记录版本。
        int version) {
}
