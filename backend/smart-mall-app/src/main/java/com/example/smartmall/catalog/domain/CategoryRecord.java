// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 保存用于类目写入校验的父节点、祖先路径、层级、启停与版本。
public record CategoryRecord(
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
        // 类目祖先路径。
        String path,
        // 显示排序值。
        int sortOrder,
        // 状态。
        String status,
        // 记录版本。
        int version) {
}
