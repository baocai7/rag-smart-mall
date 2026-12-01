// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 保存管理端属性的编码、名称、类型、单位与选项定义。
public record ManagedAttribute(
        // 记录标识。
        long id,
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
        // 是否启用。
        boolean enabled) {
}
