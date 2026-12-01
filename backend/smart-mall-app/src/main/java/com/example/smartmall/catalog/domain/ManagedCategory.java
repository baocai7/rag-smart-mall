// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 保存类目的标识、父节点、层级、启停、引用数量和版本。
public record ManagedCategory(
        // 记录标识。
        long id,
        // 父类目 ID。
        Long parentId,
        // 业务编码。
        String code,
        // 显示名称。
        String name,
        // 类目层级。
        int level,
        // 显示排序值。
        int sortOrder,
        // 是否启用。
        boolean enabled,
        // 关联的未删除商品数量。
        long productCount,
        // 记录版本。
        int version) {
}
