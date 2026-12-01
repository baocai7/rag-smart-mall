// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 保存启用类目的标识、父节点、编码、名称、层级与排序。
public record CategoryDefinition(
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
        int sortOrder) {
}
