// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 保存类目属性绑定相关的不可变字段，作为目录业务各层之间传递的数据载体。
public record ManagedCategoryAttribute(
        // 属性 ID。
        long attributeId,
        // 业务编码。
        String code,
        // 显示名称。
        String name,
        // 属性值类型。
        String valueType,
        // 数值属性单位。
        String unit,
        // 属性允许选项的 JSON。
        String optionJson,
        // 该属性是否必填。
        boolean required,
        // SKU 记录或查询条件。
        boolean sku,
        // 显示排序值。
        int sortOrder) {
}
